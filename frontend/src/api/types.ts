export type ItemType = 'FINDME' | 'CONTACTME';
export type LostStatus = 'NORMAL' | 'LOST' | 'RETURNED';

export interface SessionInfo {
  authenticated: boolean;
  id?: number;
  email?: string;
  roles: string[];
  mfaVerified: boolean;
  adminMfaRequired: boolean;
  language?: string;
}

export interface LoginResponse {
  mfaRequired: boolean;
  session?: SessionInfo;
}

export interface PublicConfig {
  languages: string[];
  maintenance: boolean;
  maintenanceMessage: string;
  registrationOpen: boolean;
  powDifficulty: number;
  footer: Record<string, string>;
  privacyUrl: string;
  imprintUrl: string;
  baseUrl: string;
}

export interface PublicPage {
  state: 'ACTIVE' | 'INACTIVE' | 'UNASSIGNED';
  itemType?: ItemType;
  greeting?: string;
  defaultGreeting?: string;
  itemName?: string;
  category?: string;
  description?: string;
  hasPhoto: boolean;
  lostStatus?: LostStatus;
  finderReward?: string;
  powDifficulty: number;
  preview: boolean;
}

export interface ContactResponse {
  conversationId: string;
  accessToken: string;
  resumeLink: string;
}

export interface QrCode {
  id: number;
  itemId: number;
  token: string;
  url: string;
  status: 'ACTIVE' | 'DEACTIVATED' | 'UNASSIGNED' | 'REPLACED';
  labelText?: string;
  scanCount: number;
  lastScannedAt?: string;
  createdAt: string;
  deactivatedAt?: string;
  deactivatedReason?: string;
}

export interface Visibility {
  name: boolean;
  description: boolean;
  photo: boolean;
  category: boolean;
  reward: boolean;
  lostStatus: boolean;
}

export interface Item {
  id: number;
  itemType: ItemType;
  categoryCode: string;
  name: string;
  description?: string;
  serialNumber?: string;
  greetingText?: string;
  finderReward?: string;
  lostStatus: LostStatus;
  lostSince?: string;
  returnedAt?: string;
  active: boolean;
  visibility: Visibility;
  hasPhoto: boolean;
  createdAt: string;
  updatedAt: string;
  qrCodes: QrCode[];
  unreadMessages: number;
  openConversations: number;
}

export interface Category {
  code: string;
  nameDe: string;
  nameEn: string;
}

export interface Message {
  id: number;
  sender: 'OWNER' | 'FINDER' | 'SYSTEM';
  body?: string;
  latitude?: number;
  longitude?: number;
  accuracy?: number;
  attachmentIds: number[];
  createdAt: string;
  own: boolean;
}

export interface Share {
  id: number;
  party: 'OWNER' | 'FINDER';
  name?: string;
  email?: string;
  phone?: string;
  createdAt: string;
  own: boolean;
}

export interface ConversationView {
  id?: number;
  publicId: string;
  status: 'OPEN' | 'CLOSED';
  closedBy?: string;
  itemId?: number;
  itemName?: string;
  itemType: ItemType;
  foundLocation?: string;
  createdAt: string;
  lastActivityAt: string;
  blockedByMe: boolean;
  blockedByOther: boolean;
  canWrite: boolean;
  messages: Message[];
  shares: Share[];
  finderEmail?: string;
  finderEmailVerified: boolean;
  unread: number;
}

export interface ConversationSummary {
  id: number;
  publicId: string;
  itemId: number;
  itemName?: string;
  itemType?: ItemType;
  status: 'OPEN' | 'CLOSED';
  createdAt: string;
  lastActivityAt: string;
  unread: number;
  lastMessagePreview?: string;
  lastSender?: string;
}

export interface Profile {
  id: number;
  email: string;
  emailVerified: boolean;
  status: string;
  firstName?: string;
  lastName?: string;
  phone?: string;
  contactEmail?: string;
  preferredLanguage: string;
  notifyEmailNewConversation: boolean;
  notifyEmailNewMessage: boolean;
  notifyEmailItemReturned: boolean;
  notifyEmailContactShared: boolean;
  notifyEmailSystem: boolean;
  totpEnabled: boolean;
  recoveryCodesLeft: number;
  plan: string;
  maxItems: number;
  maxQrPerItem: number;
  roles: string[];
  createdAt: string;
}

export interface Notification {
  id: number;
  type: string;
  title: string;
  body?: string;
  link?: string;
  readAt?: string;
  createdAt: string;
}

export interface Plan {
  code: string;
  name: string;
  priceCents: number;
  currency: string;
  billingPeriod: string;
  maxItems: number;
  maxQrPerItem: number;
  features: string[];
}

export type Row = Record<string, unknown>;
