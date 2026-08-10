# CareerFlow API Overview

This document describes **all implemented APIs** across CareerFlow microservices. It complements the Bruno collection in `bruno/`.

**Base URLs (local development):**

| Service | Direct | Via gateway |
|---------|--------|-------------|
| API Gateway | `http://localhost:9000` | — |
| User Service | `http://localhost:8081` | `/api/v1/users/**` |
| Application Service | `http://localhost:8083` | `/api/v1/applications/**` |
| Resume Service | `http://localhost:8082` | `/api/v1/resumes/**` |
| Interview Service | `http://localhost:8084` | `/api/v1/interviews/**` |
| Copilot Service | `http://localhost:8087` | `/api/v1/copilot/**` |

All business endpoints require:

```http
Authorization: Bearer <access_token>
```

Obtain a Clerk session token (see [`bruno/Auth/README.md`](../bruno/Auth/README.md)): sign in to the app, copy the Bearer token from browser DevTools, and set the Bruno collection `authToken` variable.

---

## Gateway Routes

| Path prefix | Upstream | Status |
|-------------|----------|--------|
| `/api/v1/users/**` | User Service `:8081` | Implemented |
| `/api/v1/applications/**` | Application Service `:8083` | Implemented |
| `/api/v1/resumes/**` | Resume Service `:8082` | Implemented |
| `/api/v1/interviews/**` | Interview Service `:8084` | Implemented |
| `/api/v1/copilot/**` | Copilot Service `:8087` | Implemented |

Actuator (no auth required):

| Service | Port | Liveness | Readiness | Prometheus |
|---------|------|----------|-----------|------------|
| Gateway | 9000 | `/actuator/health/liveness` | `/actuator/health/readiness` | `/actuator/prometheus` |
| User | 8081 | same path pattern | same | same |
| Application | 8083 | same | same | same |
| Resume | 8082 | same | same | same |
| Interview | 8084 | same | same | same |
| Copilot | 8087 | same | same | same |
| Notification | 8085 | same | same | same |

All business API requests should include an optional `X-Request-ID` header for log correlation. Error responses include a matching `requestId` field.

---

## User Service

Base path: `/api/v1/users`

Authentication: Valid JWT required. Role checks (`ROLE_CANDIDATE`) are **not enforced** in code yet.

---

### GET /api/v1/users/me

**Purpose:** Return the authenticated user, syncing from Clerk JWT on first request if not yet persisted.

**Request body:** None

**Response `200 OK`:**

```json
{
  "id": "8430b8f0-1090-410a-b31c-d784a9e527b1",
  "email": "candidate@careerflow.com",
  "firstName": "John",
  "lastName": "Candidate",
  "role": "CANDIDATE"
}
```

**Common errors:**

| Status | Cause |
|--------|-------|
| 401 | Missing or invalid JWT |
| 500 | Database/repository failure |

---

### GET /api/v1/users/me/profile

**Purpose:** Return the candidate profile (target roles, salary range, skills).

**Request body:** None

**Response `200 OK`:**

```json
{
  "userId": "8430b8f0-1090-410a-b31c-d784a9e527b1",
  "targetRoles": "Senior Java Developer, Staff Engineer",
  "targetSalaryMin": 130000.0,
  "targetSalaryMax": 170000.0,
  "skills": ["Java", "Spring Boot", "PostgreSQL"]
}
```

If no profile exists, an empty profile for the user is returned.

**Common errors:**

| Status | Cause |
|--------|-------|
| 401 | Missing or invalid JWT |

---

### PUT /api/v1/users/me/profile

**Purpose:** Update candidate profile fields.

**Request body:**

```json
{
  "targetRoles": "Staff Backend Engineer",
  "targetSalaryMin": 150000.0,
  "targetSalaryMax": 190000.0,
  "skills": ["Java 21", "Spring Boot 3", "Kubernetes"]
}
```

**Response `200 OK`:** Same shape as GET profile.

**Common errors:**

| Status | Cause |
|--------|-------|
| 401 | Missing or invalid JWT |
| 500 | User not found (should not occur after `/me` sync) |

---

## Application Service

Base path: `/api/v1/applications`

Authentication: Valid JWT required. All data scoped to JWT `sub`.

---

### POST /api/v1/applications

**Purpose:** Create a new job application.

**Request body:**

```json
{
  "companyName": "Stripe",
  "jobTitle": "Staff Backend Engineer",
  "location": "Remote",
  "jobUrl": "https://stripe.com/jobs/staff-backend-129481",
  "source": "REFERRAL",
  "status": "APPLIED",
  "applicationDate": "2026-06-18",
  "notes": "Referred by a former coworker.",
  "referralInfo": {
    "referred": true,
    "referrerName": "Jane Smith",
    "referrerCompanyEmail": "jane@stripe.com",
    "relationship": "Coworker"
  }
}
```

| Field | Required | Notes |
|-------|----------|-------|
| `companyName` | Yes | |
| `jobTitle` | Yes | |
| `source` | Yes | Enum — see below |
| `status` | No | Defaults to `WISHLIST` |
| `jobUrl` | No | Must be valid URL if provided |
| `resumeId` | No | UUID of an owned resume; validated via Resume Service |
| `referralInfo` | No | Embedded value object |

**Response `201 Created`:**

```json
{
  "id": "c1f729db-6014-4fb5-9fb9-dcbca9c00424",
  "companyName": "Stripe",
  "jobTitle": "Staff Backend Engineer",
  "location": "Remote",
  "jobUrl": "https://stripe.com/jobs/staff-backend-129481",
  "source": "REFERRAL",
  "status": "APPLIED",
  "applicationDate": "2026-06-18",
  "notes": "Referred by a former coworker.",
  "referralInfo": {
    "referred": true,
    "referrerName": "Jane Smith",
    "referrerCompanyEmail": "jane@stripe.com",
    "relationship": "Coworker"
  },
  "createdAt": "2026-06-18T10:10:00Z",
  "updatedAt": "2026-06-18T10:10:00Z",
  "version": 0
}
```

**Side effect:** Creates an `APPLICATION_CREATED` activity.

**Common errors:**

| Status | Cause |
|--------|-------|
| 400 | Validation failure (missing company/title, invalid URL, invalid enum) |
| 401 | Missing or invalid JWT |

Validation errors return RFC 7807 `ProblemDetail` with field messages.

---

### GET /api/v1/applications

**Purpose:** List applications for the authenticated user with optional filters and pagination.

**Query parameters:**

| Param | Type | Description |
|-------|------|-------------|
| `status` | enum | Filter by application status |
| `company` | string | Case-insensitive partial match on company name |
| `page` | int | Page index (default 0) |
| `size` | int | Page size (default 20) |
| `sort` | string | Spring Data sort (e.g. `createdAt,desc`) |

**Example:** `GET /api/v1/applications?status=INTERVIEW&company=Google&page=0&size=20`

**Response `200 OK`:** Spring Data `Page` JSON:

```json
{
  "content": [
    {
      "id": "c1f729db-6014-4fb5-9fb9-dcbca9c00424",
      "companyName": "Google",
      "jobTitle": "Senior Software Engineer",
      "status": "INTERVIEW",
      "applicationDate": "2026-06-01",
      "createdAt": "2026-06-18T10:10:00Z"
    }
  ],
  "pageable": { "pageNumber": 0, "pageSize": 20 },
  "totalElements": 1,
  "totalPages": 1,
  "size": 20,
  "number": 0,
  "first": true,
  "last": true,
  "empty": false
}
```

**Common errors:**

| Status | Cause |
|--------|-------|
| 401 | Missing or invalid JWT |

---

### GET /api/v1/applications/{id}

**Purpose:** Full application detail including optional offer and recent activities.

**Request body:** None

**Response `200 OK`:**

```json
{
  "application": {
    "id": "c1f729db-6014-4fb5-9fb9-dcbca9c00424",
    "companyName": "Stripe",
    "jobTitle": "Staff Backend Engineer",
    "location": "Remote",
    "jobUrl": "https://stripe.com/jobs/staff-backend-129481",
    "source": "REFERRAL",
    "status": "INTERVIEW",
    "applicationDate": "2026-06-18",
    "notes": "Referred by a former coworker.",
    "referralInfo": {
      "referred": true,
      "referrerName": "Jane Smith",
      "referrerCompanyEmail": "jane@stripe.com",
      "relationship": "Coworker"
    },
    "createdAt": "2026-06-18T10:10:00Z",
    "updatedAt": "2026-06-18T11:00:00Z",
    "version": 1
  },
  "offer": {
    "id": "f5819ca1-285b-4395-ac4f-6a9c1e1498b3",
    "applicationId": "c1f729db-6014-4fb5-9fb9-dcbca9c00424",
    "baseSalary": 160000.00,
    "joiningBonus": 15000.00,
    "annualBonus": 20000.00,
    "stockValue": 45000.00,
    "currency": "USD",
    "joiningDate": "2026-08-01",
    "offerStatus": "PENDING",
    "notes": "Standard package",
    "createdAt": "2026-06-18T12:00:00Z"
  },
  "recentActivities": [
    {
      "id": "a181fa3a-231a-4d14-8789-9a2c3d4e5f1b",
      "applicationId": "c1f729db-6014-4fb5-9fb9-dcbca9c00424",
      "type": "STATUS_CHANGED",
      "description": "Status changed from APPLIED to INTERVIEW for Stripe - Staff Backend Engineer",
      "createdAt": "2026-06-18T11:00:00Z"
    }
  ]
}
```

`offer` is `null` if no offer exists. `recentActivities` returns up to 10 entries.

**Common errors:**

| Status | Cause |
|--------|-------|
| 401 | Missing or invalid JWT |
| 404 | Application not found or belongs to another user |

---

### PATCH /api/v1/applications/{id}/status

**Purpose:** Update application status. Any status may transition to any other status (no workflow validation in v1).

**Request body:**

```json
{
  "status": "INTERVIEW"
}
```

**Response `200 OK`:** Same shape as GET detail (application + offer + recentActivities).

**Side effect:** Creates a `STATUS_CHANGED` activity.

**Common errors:**

| Status | Cause |
|--------|-------|
| 400 | Missing or invalid status enum |
| 401 | Missing or invalid JWT |
| 404 | Application not found or belongs to another user |

---

### PUT /api/v1/applications/{id}/offer

**Purpose:** Create or replace the offer for an application (one offer per application).

**Request body:**

```json
{
  "baseSalary": 160000.00,
  "joiningBonus": 15000.00,
  "annualBonus": 20000.00,
  "stockValue": 45000.00,
  "currency": "USD",
  "joiningDate": "2026-08-01",
  "offerStatus": "PENDING",
  "notes": "Standard offer package"
}
```

| Field | Required | Validation |
|-------|----------|------------|
| `currency` | Yes | Exactly 3 uppercase letters (ISO 4217 style, e.g. `USD`) |
| Salary fields | No | If present, must be `>= 0` |

**Response `200 OK`:** Same shape as GET detail.

**Side effect:** Creates `OFFER_ADDED` or `OFFER_UPDATED` activity.

**Common errors:**

| Status | Cause |
|--------|-------|
| 400 | Validation failure (currency format, negative salary) |
| 401 | Missing or invalid JWT |
| 404 | Application not found or belongs to another user |

---

### GET /api/v1/applications/activities

**Purpose:** Chronological activity feed for the authenticated user across all applications.

**Query parameters:**

| Param | Default | Description |
|-------|---------|-------------|
| `limit` | 50 | Max entries (capped at 100) |

**Response `200 OK`:**

```json
[
  {
    "id": "a181fa3a-231a-4d14-8789-9a2c3d4e5f1b",
    "applicationId": "c1f729db-6014-4fb5-9fb9-dcbca9c00424",
    "type": "STATUS_CHANGED",
    "description": "Status changed from APPLIED to INTERVIEW for Stripe - Staff Backend Engineer",
    "createdAt": "2026-06-18T11:00:00Z"
  }
]
```

**Common errors:**

| Status | Cause |
|--------|-------|
| 401 | Missing or invalid JWT |

---

### GET /api/v1/applications/dashboard

**Purpose:** Aggregated metrics for the authenticated user's pipeline.

**Request body:** None

**Response `200 OK`:**

```json
{
  "totalApplications": 24,
  "activeInterviews": 3,
  "offersReceived": 2,
  "rejections": 5,
  "responseRate": 41.67,
  "applicationsByStatus": {
    "WISHLIST": 4,
    "APPLIED": 10,
    "INTERVIEW": 3,
    "OFFERED": 2,
    "REJECTED": 5
  }
}
```

| Field | Definition |
|-------|------------|
| `activeInterviews` | Count where status = `INTERVIEW` |
| `offersReceived` | Count where status = `OFFERED` |
| `rejections` | Count where status = `REJECTED` |
| `responseRate` | `(count in ASSESSMENT, INTERVIEW, OFFERED, HIRED, REJECTED) / (total - WISHLIST) × 100` |
| `applicationsByStatus` | Map of status → count (statuses with zero count may be omitted) |

Metrics are computed via DB aggregation queries, not by loading all rows into memory.

**Common errors:**

| Status | Cause |
|--------|-------|
| 401 | Missing or invalid JWT |

---

## Resume Service

Base path: `/api/v1/resumes`

Authentication: Valid JWT required. All resumes scoped to `jwt.sub`.

### POST /api/v1/resumes

Create a resume version. `storageUrl` must be a valid HTTPS URL (e.g. Google Drive link). `fileName` is optional — derived from the URL when omitted.

**Request body:**

```json
{
  "label": "Backend v3",
  "fileName": "resume-backend-v3.pdf",
  "contentType": "application/pdf",
  "fileSizeBytes": 245000,
  "storageUrl": "https://drive.google.com/file/d/example/view",
  "notes": "Tailored for staff roles",
  "primary": true
}
```

**Response `201 Created`:** `ResumeResponse` (see fields below).

### GET /api/v1/resumes

List all resume versions for the authenticated user (newest first).

**Response `200 OK`:** Array of `ResumeResponse`.

### GET /api/v1/resumes/{id}

**Response `200 OK`:**

```json
{
  "id": "uuid",
  "label": "Backend v3",
  "versionNo": 3,
  "fileName": "resume-backend-v3.pdf",
  "contentType": "application/pdf",
  "fileSizeBytes": 245000,
  "storageUrl": "https://drive.google.com/file/d/example/view",
  "primary": true,
  "parseStatus": "NOT_PARSED",
  "parsedAt": null,
  "parseError": null,
  "notes": "Tailored for staff roles",
  "createdAt": "2026-06-01T10:00:00Z",
  "updatedAt": "2026-06-01T10:00:00Z",
  "version": 0
}
```

### PUT /api/v1/resumes/{id}

Update metadata (label, notes, etc.). Does not change `storageUrl` after creation.

### PUT /api/v1/resumes/{id}/primary

Set this resume as the user's primary version (clears primary on others).

### DELETE /api/v1/resumes/{id}

Soft-delete or remove resume version. Returns `204 No Content`.

**Common errors:**

| Status | Cause |
|--------|-------|
| 404 | Resume not found or not owned by caller |
| 401 | Missing or invalid JWT |

---

## Interview Service

Base path: `/api/v1/interviews`

Authentication: Valid JWT required. `applicationId` is validated via OpenFeign against Application Service.

### POST /api/v1/interviews

Schedule an interview round.

**Request body:**

```json
{
  "applicationId": "uuid",
  "roundType": "TECHNICAL",
  "title": "System design round",
  "mode": "REMOTE",
  "scheduledAt": "2026-06-15T14:00:00Z",
  "durationMinutes": 60,
  "meetingLink": "https://meet.example.com/abc",
  "location": null,
  "interviewerNames": "Jane Doe",
  "notes": "Focus on distributed systems"
}
```

**Response `201 Created`:** `InterviewResponse`.

### GET /api/v1/interviews

List/filter interviews. Query params: `applicationId`, `status`, `from`, `to` (ISO-8601).

### GET /api/v1/interviews/stats

Dashboard aggregation for the authenticated user.

**Response `200 OK`:**

```json
{
  "totalInterviews": 12,
  "activeInterviews": 3,
  "upcomingInterviews": 2,
  "completedInterviews": 7,
  "interviewsByStatus": {
    "SCHEDULED": 3,
    "COMPLETED": 7,
    "CANCELLED": 2
  }
}
```

### GET /api/v1/interviews/{id}

**Response `200 OK`:** `InterviewResponse` with `roundNumber`, `status`, `outcome`, scheduling fields.

### PUT /api/v1/interviews/{id}

Update scheduling details (title, time, meeting link, etc.).

### PATCH /api/v1/interviews/{id}/status

Body: `{ "status": "COMPLETED" }`. Status values: `SCHEDULED`, `COMPLETED`, `CANCELLED`, `RESCHEDULED`, `NO_SHOW`.

### PATCH /api/v1/interviews/{id}/outcome

Body: `{ "outcome": "PASSED" }`. Outcome values: `PENDING`, `PASSED`, `FAILED`, `PENDING_DECISION`.

### PUT /api/v1/interviews/{id}/retrospective

Upsert post-interview retrospective notes.

**Request body:**

```json
{
  "whatWentWell": "Clear communication on trade-offs",
  "whatToImprove": "More structured STAR answers",
  "questionsAsked": "Design a rate limiter",
  "selfRating": 4,
  "followUpActions": "Review Redis sliding window"
}
```

### GET /api/v1/interviews/{id}/retrospective

**Response `200 OK`:** `RetrospectiveResponse` or `404` if none exists.

### DELETE /api/v1/interviews/{id}

Returns `204 No Content`.

**Common errors:**

| Status | Cause |
|--------|-------|
| 404 | Interview not found, wrong owner, or invalid `applicationId` |
| 401 | Missing or invalid JWT |

---

## Enumerations

### ApplicationStatus

`WISHLIST`, `APPLIED`, `ASSESSMENT`, `INTERVIEW`, `OFFERED`, `HIRED`, `REJECTED`, `WITHDRAWN`

### ApplicationSource

`LINKEDIN`, `REFERRAL`, `COMPANY_WEBSITE`, `INDEED`, `NAUKRI`, `WELLFOUND`, `INSTAHYRE`, `OTHER`

### ActivityType

`APPLICATION_CREATED`, `STATUS_CHANGED`, `NOTE_UPDATED`, `OFFER_ADDED`, `OFFER_UPDATED`

(`NOTE_UPDATED` is defined but not yet emitted by any endpoint.)

### OfferStatus

`PENDING`, `ACCEPTED`, `REJECTED`, `NEGOTIATING`, `EXPIRED`

### ParseStatus (Resume)

`NOT_PARSED`, `PENDING`, `PROCESSING`, `COMPLETED`, `FAILED`

### RoundType (Interview)

`PHONE_SCREEN`, `TECHNICAL`, `SYSTEM_DESIGN`, `BEHAVIORAL`, `HIRING_MANAGER`, `HR`, `ONSITE`

### InterviewMode

`REMOTE`, `ONSITE`, `PHONE`

### InterviewStatus

`SCHEDULED`, `COMPLETED`, `CANCELLED`, `RESCHEDULED`, `NO_SHOW`

### InterviewOutcome

`PENDING`, `PASSED`, `FAILED`, `PENDING_DECISION`

---

## Copilot Service

Base path: `/api/v1/copilot`

Authentication: Valid JWT required. The copilot executes tools using the caller's JWT against existing services.

### POST /api/v1/copilot/conversations

Creates a conversation for the authenticated user. The optional `title` defaults to `"New conversation"`; the frontend typically creates conversations lazily on the first chat message and the title is replaced with that message (truncated to 60 characters) when the first user message is persisted.

**Response `201 Created`:**

```json
{
  "id": "a1b2c3d4-e5f6-7890-abcd-ef1234567890",
  "title": "New conversation",
  "createdAt": "2026-07-23T10:00:00Z",
  "updatedAt": "2026-07-23T10:00:00Z"
}
```

### GET /api/v1/copilot/conversations

Lists conversations for the authenticated user (paginated).

### GET /api/v1/copilot/conversations/{id}

Returns conversation metadata and message history. Cross-user access returns **404**.

### POST /api/v1/copilot/chat

SSE streaming chat endpoint. Request:

```json
{
  "conversationId": "a1b2c3d4-e5f6-7890-abcd-ef1234567890",
  "message": "Show my dashboard metrics",
  "confirmationToken": null,
  "idempotencyKey": "optional-for-writes"
}
```

**Response:** `text/event-stream` with events `token`, `tool_call`, `confirmation_required`, `tool_result`, `message`, `error`, `done`.

For write tools, the stream emits `confirmation_required` with a `confirmationToken`. Send a follow-up request with the token (and no `message`) to execute after user approval.

### POST /api/v1/copilot/stt

Speech-to-text for voice input. Accepts `multipart/form-data` with part name `audio` (WebM/Opus, OGG, or MP4 from `MediaRecorder`).

**Response `200 OK`:**

```json
{
  "text": "Move my Stripe application to interviewing",
  "durationMs": 842
}
```

Errors use the same `{ "message", "category" }` shape as copilot LLM failures (`VALIDATION`, `PROVIDER_RATE_LIMIT`, `PROVIDER_AUTH`, `NETWORK`, etc.). Rate limiting shares the copilot per-user limit with chat.

The frontend fills the chat composer with `text`; the user sends manually via `POST /chat`. See [ADR-020](./decisions/ADR-020-server-side-speech-to-text.md).

**Frontend session model (dock):**

The dock does not auto-restore arbitrary old conversations from `localStorage`. It keeps a tab-scoped pointer in `sessionStorage` (`copilot.session:{jwt.sub}`) with a 60-minute idle TTL. Reload within TTL rehydrates via `GET /conversations/{id}`; new tab, browser restart, or idle expiry opens an empty chat. All conversations remain listed on the full Copilot page (`GET /conversations`). See [ADR-015](./decisions/ADR-015-copilot-session-scoping-and-dock-layout.md).

**LLM configuration:**

| Env var | Purpose |
|---------|---------|
| `GEMINI_API_KEY` | Gemini chat provider (OpenAI-compatible API) |
| `GROQ_API_KEY` | Groq chat provider **and** Whisper STT (required for voice even when chat uses Gemini) |
| `COPILOT_LLM_PROVIDER` | Chat LLM: `gemini` (default) or `groq` |
| `GROQ_STT_MODEL` | Whisper model (default `whisper-large-v3-turbo`) |
| `COPILOT_STT_ENABLED` | Enable/disable STT endpoint (default `true`) |
| `COPILOT_STT_LANGUAGE` | Whisper language hint (default `en`) |

---

## Global Error Format (Application Service)

Application Service returns RFC 7807 `ProblemDetail` for handled errors:

```json
{
  "type": "about:blank",
  "title": "Not Found",
  "status": 404,
  "detail": "Application not found"
}
```

User Service does not yet have a global exception handler.

---

## Deferred APIs (not implemented)

- In-app notification inbox REST API
- Admin-only management endpoints
- Real-time email/SMS delivery webhooks

---

## Bruno Collection Mapping

Core requests plus Resume, Interview, and Copilot collections under `bruno/`.

| Bruno request | Endpoint |
|---------------|----------|
| Create Application | `POST /api/v1/applications` |
| List Applications | `GET /api/v1/applications` |
| Get Application Details | `GET /api/v1/applications/{id}` |
| Update Application Status | `PATCH /api/v1/applications/{id}/status` |
| Upsert Offer | `PUT /api/v1/applications/{id}/offer` |
| Get Activity Timeline | `GET /api/v1/applications/activities` |
| Get Dashboard | `GET /api/v1/applications/dashboard` |
| Get Current User | `GET /api/v1/users/me` |
| Get Candidate Profile | `GET /api/v1/users/me/profile` |
| Update Candidate Profile | `PUT /api/v1/users/me/profile` |
| Create Resume | `POST /api/v1/resumes` |
| List Resumes | `GET /api/v1/resumes` |
| Schedule Interview | `POST /api/v1/interviews` |
| Interview Stats | `GET /api/v1/interviews/stats` |
| Create Conversation | `POST /api/v1/copilot/conversations` |
| Copilot Chat (SSE) | `POST /api/v1/copilot/chat` |

Use `{{applicationId}}` variable in Bruno for ID-based requests after creating an application.
