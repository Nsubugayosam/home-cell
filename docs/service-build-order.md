# Home Cell — Business Service Build Order Analysis

**Status:** analysis only, no implementation started.
**Scope:** determines the dependency order for the remaining business services — Cell, Membership,
Matching, Notification, Audit — given that Authentication/Identity Service, API Gateway, and
Discovery Service (Eureka) are already built.

Sources: Document 1 (SRS), Document 2 (MCAES — Matching & Cell Assignment Engine Specification),
Document 6 (KEACS — Kafka Event & Asynchronous Communication Specification), Document 7 (Database
Design & Schema Specification), Document 10 (Functional Workflows & Business Process
Specification), Document 11 (Data Model & Database Schema Specification), and the Backend Services
Architecture Specification — all under `church cell/` — cross-checked against the existing codebase
(`authentication-service`'s seeded RBAC permission catalog, `api-gateway`'s route/swagger
placeholders, `infra/kafka/topics.conf`).

**No document states an explicit build order.** The recommendation below is derived from the
entity relationships and Kafka producer/consumer wiring the documents *do* specify, which make the
dependency graph unambiguous even though no doc spells out a sequence.

## Recommendation: build Cell Service first

### Why it comes first

Cell Service is the only one of the five remaining services with **zero inbound dependencies** on
any other business service. It:

- Produces `church.cell.events` and consumes nothing from Membership, Matching, Notification, or
  Audit.
- Owns the one entity (`cells`) that every other business service's data model references, directly
  or via an event-sourced projection.
- Needs only Authentication (already built) to function — RBAC checks for `CELL:CREATE`,
  `CELL:UPDATE`, etc. are already seeded in `SuperAdminBootstrapInitializer`, assigned to
  `ADMIN`/`CELL_COORDINATOR`/`CELL_LEADER`.

This isn't an inference from general microservice principles — it's what Document 6's own
consumer-group table and Documents 7/11's schema definitions establish directly: Cell is the
upstream source, everything else is downstream.

### What depends on it

- **Membership Service** — its `membership_requests`/`memberships` tables carry a `cell_id`
  (explicitly documented as a *logical reference, not a cross-schema FK*, per Doc 11 §19/§32/§56
  and Doc 7 §24/§39 — consistent with the "separate schema per service, Kafka-only" rule already
  enforced in Authentication). It also consumes `CellDeactivated` from `church.cell.events`
  (Doc 7 §67, Doc 11 §40) to apply business rules when a cell goes inactive.
- **Matching Service** — its entire search index (`cell_search_projection`) is a **local,
  event-sourced replica** of Cell data, explicitly required to be built this way: Document 2 §39 is
  titled "No Direct Cell Database Access" — *"Even though cell_schema and matching_schema exist in
  the same physical database, Matching Service code must not directly query cell_schema."* It
  consumes `CellCreated`, `CellUpdated`, `CellActivated`, `CellDeactivated`, `CellCapacityChanged`,
  `CellMeetingScheduleChanged`, `CellLocationChanged`.
- **Audit Service** — consumes Cell-domain events for the compliance trail (Doc 6 §40/§45), but has
  nothing to build against structurally — it's a pass-through sink regardless of order.
- **Notification Service** — indirectly, once cell-related user-facing messages exist (e.g. "your
  cell was deactivated").

### Data/entities it needs

Per Document 11 §18 / Document 7 §17, `cell_schema.cells`: `id, name, description, status,
capacity, accepting_members, created_by, created_at, updated_at, version`. Notably: **no live
member-count field belongs here** — Document 11 §39 is explicit that the dynamic occupancy figure
(`current_member_count`) lives only in Matching's projection, populated from Membership's events,
not computed by Cell itself. Cell only owns the static `capacity` ceiling. This keeps Cell Service
genuinely dependency-free — it never needs Membership to exist to be correct.

### Dependencies on existing services

Only **Authentication/Identity Service** (JWT validation via the shared
`AuthenticationServiceClient`-style delegation pattern already used elsewhere, and RBAC checks
against permissions already seeded: `CELL:VIEW/CREATE/UPDATE/DELETE/ACTIVATE/DEACTIVATE/
MANAGE_MEMBERS`). No dependency on API Gateway beyond routing (already scaffolded as commented-out
placeholders in `api-gateway/application.yml`, in exactly this order) or Discovery Service beyond
standard Eureka registration (same pattern as the three existing services).

## Recommended order for the rest

**1. Cell Service → 2. Membership Service → 3. Matching Service → 4. Notification Service and
5. Audit Service** (parallelizable, order between these two doesn't matter)

- **Membership Service second**: its only documented upstream dependency is Cell (`cell_id`
  reference + `CellDeactivated` consumption). It doesn't need Matching or Notification to exist — a
  membership request can target a cell by ID without the search/discovery layer being built yet
  (search is a UX convenience on top of the same cell data, not a prerequisite for the
  request/approval workflow itself).
- **Matching Service third**: this is where the evidence is strongest for *not* building it before
  Membership. Document 6 §17 explicitly lists a `matching-service-group` consumer group on
  `church.membership.events`, and Document 6 §39 states `MembershipApproved` updates
  `current_member_count` in Matching's own projection. Document 2 (MCAES) itself only lists
  Cell-domain events in its own "Kafka Events Consumed" section (§32) — the one inconsistency found
  in the corpus — but four other documents (Doc 6 §17/§39, Doc 7, Doc 10, Doc 11) independently
  corroborate the membership-events dependency, and Doc 6 itself flags its example event-registry
  table as non-final. Building Matching before Membership would mean shipping a search engine that
  can never show accurate capacity/availability.
- **Notification and Audit last, order-independent**: both are pure Kafka consumers with **no
  topic of their own that anything else depends on** (there is no `church.matching.events` or
  dependency chain running back out of either). They have nothing meaningful to consume until
  Cell/Membership are emitting real events, but neither blocks the other, and neither blocks
  anything upstream. Audit in particular is architecturally inert with respect to build order — it's
  a terminal sink regardless of when it's built.

## Kafka producer/consumer map (Document 6, corroborated by Docs 7, 10, 11, Backend Architecture Spec)

Topics defined (Doc 6 §15): `church.identity.events`, `church.cell.events`,
`church.membership.events`, `church.notification.events`, `church.audit.events`. **There is no
`church.matching.events` topic anywhere in the corpus** — Matching Service is a pure consumer; it
owns no outbound business topic.

| Topic | Producer | Consumers (as stated) |
|---|---|---|
| `church.cell.events` | Cell Service (Doc 6 §16, §45) | **Matching Service** (Doc 6 §5, §33, §36; explicit in every doc) and **Audit** (Doc 6 §45). Also **Membership Service** — Doc 7 §67 and Doc 11 §40: *"Cell Service → CellDeactivated → Kafka → Membership Service. The Membership Service can then apply the appropriate local business rules."* |
| `church.membership.events` | Membership Service | Doc 6 §17 gives the consumer-group list explicitly: `notification-service-group`, **`matching-service-group`**, `audit-service-group`. Doc 6 §39: *"MembershipApproved may update: current_member_count in the Matching Service."* Confirmed again in Doc 10 §54, Doc 11 §73, and Backend Spec §61. |
| `church.notification.events` | Notification Service (Doc 6 §6) | Not specified as consumed by any of the five business services in this corpus — appears to be for a future/internal use. |
| `church.audit.events` | Audit Service | No consumers specified — audit is a terminal sink. |

**Inconsistency worth flagging:** Doc 6's own illustrative "Event Contract Registry" (§45) lists
`MembershipApproved` → Producer: Membership Service → Consumers: Notification, Audit only
(omitting Matching), contradicting §17/§39 of the same document and every other document's
data-flow diagrams. Doc 6 itself flags this table as non-final (*"The exact list shall be expanded
as the system is implemented"*), so §17/§39 and cross-document corroboration are treated as
authoritative over §45's example table.

## Corroborating signals already in the codebase

Three independent things already reflect exactly this ordering, all written before this analysis
was requested:

- `SuperAdminBootstrapInitializer`'s permission catalog seeds `CELL:*` and `MEMBERSHIP:*` resources
  but **no `MATCHING:*` resource at all** — consistent with Matching being a public/read-oriented
  projection rather than an independently RBAC-managed entity, i.e. it's architecturally "lighter"
  and derivative of the other two.
- `api-gateway/application.yml`'s commented-out swagger placeholders already list the five services
  in exactly this order: `cell-service, membership-service, matching-service, notification-service,
  audit-service` — matching the Backend Services Architecture Specification's own enumeration
  (§2, §3, §9, §37, §47, §71) verbatim.
- `infra/kafka/topics.conf` currently only has `church.identity.events` and
  `church.notification.events` — `church.cell.events` and `church.membership.events` don't exist
  yet and will need to be added to that manifest (plus a corresponding
  `KafkaTopicManifestConsistencyTest`-style check in the new service) the moment Cell Service is
  built, per the infrastructure-managed provisioning approach already in place.

## No explicit build-sequence statement found

A targeted keyword search (MVP, phase, roadmap, sprint, milestone, "implemented before," "build
order/sequence," "dependency order," "foundational") across Documents 1, 2, 6, 7, 10, 11, and the
Backend Services Architecture Specification returned zero genuine hits. The only "before" matches
were UI-flow sequencing statements (e.g. "before requesting membership"), not build-order guidance.
The ordering above is derived entirely from the entity/event dependency graph the documents
establish, not a sequence they declare outright.
