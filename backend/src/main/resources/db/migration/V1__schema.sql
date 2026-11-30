-- =====================================================================
-- FindMe – Kernschema (PostgreSQL 16)
-- Konventionen: bigint-Identity als interne Primärschlüssel; öffentlich
-- sichtbare Kennungen (QR-Token, Konversations-ID) sind separate,
-- kryptografisch zufällige Strings. Zeitstempel als timestamptz (UTC).
-- =====================================================================

-- ---------------------------------------------------------------------
-- Benutzer und Rollen
-- ---------------------------------------------------------------------
create table roles (
    id          smallint generated always as identity primary key,
    name        varchar(32) not null unique,
    description varchar(200)
);

create table plans (
    id               integer generated always as identity primary key,
    code             varchar(30)  not null unique,
    name             varchar(80)  not null,
    price_cents      integer      not null default 0 check (price_cents >= 0),
    currency         varchar(3)   not null default 'EUR',
    billing_period   varchar(10)  not null default 'MONTH' check (billing_period in ('MONTH', 'YEAR', 'CUSTOM')),
    max_items        integer      not null check (max_items >= 0),
    max_qr_per_item  integer      not null default 3 check (max_qr_per_item >= 1),
    features         text         not null default '',
    active           boolean      not null default true,
    public_visible   boolean      not null default true,
    sort_order       integer      not null default 0,
    created_at       timestamptz  not null default now(),
    updated_at       timestamptz  not null default now()
);

create table users (
    id                     bigint generated always as identity primary key,
    email                  varchar(320) not null,
    password_hash          varchar(255) not null,
    status                 varchar(24)  not null default 'PENDING_VERIFICATION'
        check (status in ('PENDING_VERIFICATION', 'ACTIVE', 'DEACTIVATED', 'BLOCKED', 'DELETION_REQUESTED')),
    email_verified_at      timestamptz,
    totp_secret_enc        varchar(255),
    totp_enabled           boolean      not null default false,
    failed_login_count     integer      not null default 0,
    locked_until           timestamptz,
    last_login_at          timestamptz,
    item_limit_override    integer check (item_limit_override is null or item_limit_override >= 0),
    blocked_reason         varchar(500),
    deletion_requested_at  timestamptz,
    created_at             timestamptz  not null default now(),
    updated_at             timestamptz  not null default now(),
    version                bigint       not null default 0
);
create unique index ux_users_email_lower on users (lower(email));
create index ix_users_status on users (status);
create index ix_users_created_at on users (created_at);

create table user_roles (
    user_id bigint   not null references users (id) on delete cascade,
    role_id smallint not null references roles (id),
    primary key (user_id, role_id)
);

create table user_profiles (
    user_id                      bigint primary key references users (id) on delete cascade,
    first_name                   varchar(100),
    last_name                    varchar(100),
    phone                        varchar(40),
    contact_email                varchar(320),
    preferred_language           varchar(5)  not null default 'de',
    notify_email_new_conversation boolean    not null default true,
    notify_email_new_message     boolean     not null default true,
    notify_email_item_returned   boolean     not null default false,
    notify_email_contact_shared  boolean     not null default false,
    notify_email_system          boolean     not null default true,
    updated_at                   timestamptz not null default now()
);

create table user_recovery_codes (
    id         bigint generated always as identity primary key,
    user_id    bigint      not null references users (id) on delete cascade,
    code_hash  varchar(64) not null,
    used_at    timestamptz,
    created_at timestamptz not null default now()
);
create index ix_recovery_codes_user on user_recovery_codes (user_id);

-- Einmal-Token für E-Mail-Verifizierung und Passwort-Reset (nur Hash gespeichert)
create table auth_tokens (
    id         bigint generated always as identity primary key,
    user_id    bigint      not null references users (id) on delete cascade,
    purpose    varchar(24) not null check (purpose in ('EMAIL_VERIFICATION', 'PASSWORD_RESET')),
    token_hash varchar(64) not null unique,
    expires_at timestamptz not null,
    used_at    timestamptz,
    created_at timestamptz not null default now()
);
create index ix_auth_tokens_user on auth_tokens (user_id, purpose);

create table subscriptions (
    id         bigint generated always as identity primary key,
    user_id    bigint      not null references users (id) on delete cascade,
    plan_id    integer     not null references plans (id),
    status     varchar(16) not null default 'ACTIVE' check (status in ('ACTIVE', 'CANCELLED', 'EXPIRED')),
    started_at timestamptz not null default now(),
    ends_at    timestamptz,
    note       varchar(500),
    created_at timestamptz not null default now()
);
create index ix_subscriptions_user on subscriptions (user_id, status);
create unique index ux_subscriptions_one_active on subscriptions (user_id) where status = 'ACTIVE';

-- ---------------------------------------------------------------------
-- Gegenstände und Kategorien
-- ---------------------------------------------------------------------
create table item_categories (
    id         integer generated always as identity primary key,
    code       varchar(40)  not null unique,
    name_de    varchar(80)  not null,
    name_en    varchar(80)  not null,
    sort_order integer      not null default 0,
    active     boolean      not null default true
);

create table items (
    id                bigint generated always as identity primary key,
    owner_id          bigint       not null references users (id) on delete cascade,
    item_type         varchar(10)  not null check (item_type in ('FINDME', 'CONTACTME')),
    category_id       integer      not null references item_categories (id),
    name              varchar(120) not null,
    description       varchar(2000),
    serial_number     varchar(120),
    greeting_text     varchar(1000),
    finder_reward     varchar(200),
    lost_status       varchar(10)  not null default 'NORMAL' check (lost_status in ('NORMAL', 'LOST', 'RETURNED')),
    lost_since        timestamptz,
    returned_at       timestamptz,
    active            boolean      not null default true,
    show_name         boolean      not null default true,
    show_description  boolean      not null default false,
    show_photo        boolean      not null default false,
    show_category     boolean      not null default true,
    show_reward       boolean      not null default true,
    show_lost_status  boolean      not null default true,
    photo_attachment_id bigint,
    created_at        timestamptz  not null default now(),
    updated_at        timestamptz  not null default now(),
    deleted_at        timestamptz,
    version           bigint       not null default 0,
    constraint ck_items_contactme_not_lost check (item_type = 'FINDME' or lost_status = 'NORMAL')
);
create index ix_items_owner on items (owner_id) where deleted_at is null;
create index ix_items_name_lower on items (lower(name));

-- ---------------------------------------------------------------------
-- QR-Codes, Vorratscodes, Aufrufe
-- ---------------------------------------------------------------------
create table qr_stock_batches (
    id          bigint generated always as identity primary key,
    created_by  bigint      references users (id) on delete set null,
    quantity    integer     not null check (quantity > 0),
    item_type   varchar(10) not null check (item_type in ('FINDME', 'CONTACTME')),
    note        varchar(500),
    created_at  timestamptz not null default now()
);

create table qr_codes (
    id              bigint generated always as identity primary key,
    token           varchar(32)  not null unique,
    item_id         bigint       references items (id) on delete cascade,
    stock_batch_id  bigint       references qr_stock_batches (id) on delete set null,
    stock_item_type varchar(10)  check (stock_item_type in ('FINDME', 'CONTACTME')),
    status          varchar(12)  not null default 'ACTIVE'
        check (status in ('ACTIVE', 'DEACTIVATED', 'UNASSIGNED', 'REPLACED')),
    label_text      varchar(60),
    replaced_by_id  bigint       references qr_codes (id) on delete set null,
    scan_count      bigint       not null default 0,
    last_scanned_at timestamptz,
    assigned_at     timestamptz,
    deactivated_at  timestamptz,
    deactivated_reason varchar(200),
    created_at      timestamptz  not null default now(),
    constraint ck_qr_assignment check (
        (status = 'UNASSIGNED' and item_id is null) or (status <> 'UNASSIGNED' and (item_id is not null or stock_batch_id is not null))
    )
);
create index ix_qr_codes_item on qr_codes (item_id);
create index ix_qr_codes_batch on qr_codes (stock_batch_id);

create table activation_codes (
    id              bigint generated always as identity primary key,
    qr_code_id      bigint      not null unique references qr_codes (id) on delete cascade,
    code_hash       varchar(64) not null,
    failed_attempts integer     not null default 0,
    used_at         timestamptz,
    used_by         bigint      references users (id) on delete set null,
    created_at      timestamptz not null default now()
);

-- Technische Aufrufprotokolle: bewusst ohne IP-Adresse (Datensparsamkeit)
create table scan_events (
    id           bigint generated always as identity primary key,
    qr_code_id   bigint      not null references qr_codes (id) on delete cascade,
    scanned_at   timestamptz not null default now(),
    device_class varchar(10) not null default 'OTHER' check (device_class in ('MOBILE', 'DESKTOP', 'BOT', 'OTHER'))
);
create index ix_scan_events_qr_time on scan_events (qr_code_id, scanned_at);
create index ix_scan_events_time on scan_events (scanned_at);

-- ---------------------------------------------------------------------
-- Konversationen und Nachrichten
-- ---------------------------------------------------------------------
create table conversations (
    id                       bigint generated always as identity primary key,
    public_id                varchar(32)  not null unique,
    item_id                  bigint       not null references items (id) on delete cascade,
    qr_code_id               bigint       references qr_codes (id) on delete set null,
    owner_id                 bigint       not null references users (id) on delete cascade,
    status                   varchar(8)   not null default 'OPEN' check (status in ('OPEN', 'CLOSED')),
    closed_by                varchar(8)   check (closed_by in ('OWNER', 'FINDER', 'SYSTEM', 'ADMIN')),
    closed_at                timestamptz,
    blocked_by_owner         boolean      not null default false,
    blocked_by_finder        boolean      not null default false,
    found_location_text      varchar(500),
    finder_email             varchar(320),
    finder_email_verified_at timestamptz,
    finder_language          varchar(5)   not null default 'de',
    owner_last_read_at       timestamptz,
    finder_last_read_at      timestamptz,
    owner_notified_at        timestamptz,
    finder_notified_at       timestamptz,
    last_activity_at         timestamptz  not null default now(),
    created_at               timestamptz  not null default now()
);
create index ix_conversations_owner on conversations (owner_id, last_activity_at desc);
create index ix_conversations_item on conversations (item_id);
create index ix_conversations_finder_email on conversations (lower(finder_email)) where finder_email_verified_at is not null;
create index ix_conversations_activity on conversations (status, last_activity_at);

-- Zugangstoken für nicht registrierte Finder (nur SHA-256-Hash, widerrufbar)
create table finder_access_tokens (
    id              bigint generated always as identity primary key,
    conversation_id bigint      not null references conversations (id) on delete cascade,
    token_hash      varchar(64) not null unique,
    created_at      timestamptz not null default now(),
    last_used_at    timestamptz,
    expires_at      timestamptz not null,
    revoked_at      timestamptz
);
create index ix_finder_tokens_conv on finder_access_tokens (conversation_id);

-- Bestätigung der freiwillig hinterlegten Finder-E-Mail
create table finder_email_tokens (
    id              bigint generated always as identity primary key,
    conversation_id bigint       not null references conversations (id) on delete cascade,
    email           varchar(320) not null,
    purpose         varchar(16)  not null check (purpose in ('VERIFY', 'RECOVER')),
    token_hash      varchar(64)  not null unique,
    expires_at      timestamptz  not null,
    used_at         timestamptz,
    created_at      timestamptz  not null default now()
);

create table messages (
    id                bigint generated always as identity primary key,
    conversation_id   bigint        not null references conversations (id) on delete cascade,
    sender            varchar(8)    not null check (sender in ('OWNER', 'FINDER', 'SYSTEM')),
    body              varchar(4000),
    latitude          numeric(9, 6) check (latitude between -90 and 90),
    longitude         numeric(9, 6) check (longitude between -180 and 180),
    location_accuracy integer,
    reported          boolean       not null default false,
    created_at        timestamptz   not null default now(),
    constraint ck_message_location check ((latitude is null) = (longitude is null))
);
create index ix_messages_conv_time on messages (conversation_id, created_at);

create table attachments (
    id              bigint generated always as identity primary key,
    owner_kind      varchar(8)   not null check (owner_kind in ('ITEM', 'MESSAGE')),
    item_id         bigint       references items (id) on delete cascade,
    message_id      bigint       references messages (id) on delete cascade,
    conversation_id bigint       references conversations (id) on delete cascade,
    storage_key     varchar(200) not null unique,
    content_type    varchar(40)  not null,
    size_bytes      bigint       not null check (size_bytes > 0),
    width           integer,
    height          integer,
    sha256          varchar(64)  not null,
    created_at      timestamptz  not null default now(),
    constraint ck_attachment_owner check (
        (owner_kind = 'ITEM' and item_id is not null) or (owner_kind = 'MESSAGE' and message_id is not null and conversation_id is not null)
    )
);
create index ix_attachments_message on attachments (message_id);
create index ix_attachments_item on attachments (item_id);

alter table items add constraint fk_items_photo foreign key (photo_attachment_id) references attachments (id) on delete set null;

-- Gezielte, konversationsbezogene Freigabe von Kontaktdaten (Momentaufnahme der Werte)
create table contact_shares (
    id              bigint generated always as identity primary key,
    conversation_id bigint       not null references conversations (id) on delete cascade,
    party           varchar(8)   not null check (party in ('OWNER', 'FINDER')),
    shared_name     varchar(200),
    shared_email    varchar(320),
    shared_phone    varchar(40),
    confirmed       boolean      not null check (confirmed),
    created_at      timestamptz  not null default now(),
    revoked_at      timestamptz,
    constraint ck_share_not_empty check (shared_name is not null or shared_email is not null or shared_phone is not null)
);
create index ix_contact_shares_conv on contact_shares (conversation_id);

-- ---------------------------------------------------------------------
-- Benachrichtigungen, Meldungen, Protokolle
-- ---------------------------------------------------------------------
create table notifications (
    id         bigint generated always as identity primary key,
    user_id    bigint       not null references users (id) on delete cascade,
    type       varchar(32)  not null,
    title      varchar(200) not null,
    body       varchar(1000),
    link       varchar(300),
    read_at    timestamptz,
    emailed_at timestamptz,
    created_at timestamptz  not null default now()
);
create index ix_notifications_user on notifications (user_id, created_at desc);

create table abuse_reports (
    id               bigint generated always as identity primary key,
    reporter_kind    varchar(8)   not null check (reporter_kind in ('USER', 'FINDER', 'ADMIN', 'ANONYMOUS')),
    reporter_user_id bigint       references users (id) on delete set null,
    conversation_id  bigint       references conversations (id) on delete set null,
    message_id       bigint       references messages (id) on delete set null,
    qr_code_id       bigint       references qr_codes (id) on delete set null,
    item_id          bigint       references items (id) on delete set null,
    reason           varchar(32)  not null check (reason in ('SPAM', 'HARASSMENT', 'FRAUD', 'ILLEGAL', 'PRIVACY', 'OTHER')),
    details          varchar(2000),
    status           varchar(12)  not null default 'OPEN' check (status in ('OPEN', 'IN_REVIEW', 'RESOLVED', 'REJECTED')),
    assigned_to      bigint       references users (id) on delete set null,
    resolution_note  varchar(2000),
    created_at       timestamptz  not null default now(),
    updated_at       timestamptz  not null default now(),
    resolved_at      timestamptz
);
create index ix_abuse_reports_status on abuse_reports (status, created_at);

create table audit_logs (
    id            bigint generated always as identity primary key,
    actor_user_id bigint       references users (id) on delete set null,
    actor_email   varchar(320),
    action        varchar(60)  not null,
    target_type   varchar(40),
    target_id     varchar(64),
    reason        varchar(1000),
    details       text,
    created_at    timestamptz  not null default now()
);
create index ix_audit_logs_time on audit_logs (created_at desc);
create index ix_audit_logs_target on audit_logs (target_type, target_id);

create table security_events (
    id         bigint generated always as identity primary key,
    user_id    bigint      references users (id) on delete set null,
    event_type varchar(40) not null,
    ip_hash    varchar(64),
    details    varchar(1000),
    created_at timestamptz not null default now()
);
create index ix_security_events_time on security_events (created_at);
create index ix_security_events_user on security_events (user_id, created_at);

-- ---------------------------------------------------------------------
-- Konfiguration
-- ---------------------------------------------------------------------
create table system_settings (
    key         varchar(100) primary key,
    value       text         not null,
    value_type  varchar(10)  not null default 'STRING' check (value_type in ('STRING', 'INT', 'BOOL', 'TEXT', 'LIST')),
    description varchar(300),
    updated_at  timestamptz  not null default now(),
    updated_by  bigint       references users (id) on delete set null
);

create table email_templates (
    code       varchar(40)  not null,
    language   varchar(5)   not null,
    subject    varchar(200) not null,
    body       text         not null,
    updated_at timestamptz  not null default now(),
    primary key (code, language)
);
