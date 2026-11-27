# Verwendete Bibliotheken und Lizenzen

Alle direkten Abhängigkeiten stehen unter freien, kommerziell nutzbaren Lizenzen. Transitive Abhängigkeiten lassen
sich mit `mvn license:aggregate-third-party-report` bzw. `npx license-checker --production` vollständig auflisten.

## Backend

| Bibliothek | Zweck | Lizenz |
|---|---|---|
| Spring Boot 3.5 (Web, Validation, Security, Data JPA, Mail, Actuator) | Anwendungsrahmen | Apache-2.0 |
| Spring Session JDBC | Sitzungen in PostgreSQL | Apache-2.0 |
| Hibernate ORM | JPA-Implementierung | Apache-2.0 (ab 7) bzw. LGPL-2.1 (6.x) |
| Flyway (Core, PostgreSQL) | Datenbankmigrationen | Apache-2.0 |
| PostgreSQL JDBC | Datenbanktreiber | BSD-2-Clause |
| Bouncy Castle (bcprov-jdk18on) | Argon2id | MIT |
| ZXing (core, javase) | QR-Code-Erzeugung | Apache-2.0 |
| Apache PDFBox | PDF-Etiketten | Apache-2.0 |
| AWS SDK for Java v2 (S3, URL-Connection-Client) | S3-kompatibler Object Storage | Apache-2.0 |
| springdoc-openapi | OpenAPI/Swagger UI | Apache-2.0 |
| Micrometer Prometheus Registry | Metriken | Apache-2.0 |
| JUnit 5, AssertJ, Mockito, Spring Test, Testcontainers | Tests | EPL-2.0, Apache-2.0, MIT |

## Frontend

| Bibliothek | Zweck | Lizenz |
|---|---|---|
| React, React DOM | Oberfläche | MIT |
| React Router | Routing | MIT |
| Vite, @vitejs/plugin-react | Build | MIT |
| TypeScript | Typprüfung | Apache-2.0 |
| Vitest, jsdom, Testing Library | Tests | MIT |

## Laufzeitumgebung (Container)

| Komponente | Lizenz |
|---|---|
| Eclipse Temurin JRE 21 | GPL-2.0 mit Classpath Exception |
| PostgreSQL 16 | PostgreSQL License |
| Nginx | BSD-2-Clause |
| MinIO | AGPL-3.0 (nur unverändert als separater Dienst genutzt; für Produktion ggf. durch einen S3-Dienst eines EU-Anbieters ersetzen) |
| Mailpit (nur Test) | MIT |
| Node.js (nur Build) | MIT |

Kartenlinks verweisen auf OpenStreetMap (Daten © OpenStreetMap-Mitwirkende, ODbL); es werden keine Kartendaten
eingebettet.
