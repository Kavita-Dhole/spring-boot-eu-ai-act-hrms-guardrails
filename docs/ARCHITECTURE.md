System Architecture & EU AI Act / GDPR Compliance Mapping


1. High-Level Request & Guardrail Flow

```mermaid
flowchart TD
A[Chat UI / API Client] -->|POST /api/v1/hrms/query + Identity Headers| B[HrmsAssistantController]
B --> C{Deterministic Policy Gatekeeper}
C -->|Payroll / Payslip & Not Self| D[HARD BLOCK: BLOCKED_CONFIDENTIAL_PAYROLL]
C -->|Unauthorized Caller| E[HARD BLOCK: DENIED_UNAUTHORIZED]
C -->|Authorized Role: SELF / MANAGER / HR| F[Pre-LLM Data Scope Filter]
F -->|Strips restricted fields before prompt build| G[Local Ollama LLM - llama3.2]
G --> H[Wrap Response + EU AI Act Art. 50 Metadata]
D --> I[JSON Response + Governance Audit]
E --> I
H --> I
```

2. Rules Implemented in the Current Prototype


Rule / Control	Where It Lives in Code	Regulatory Target	How It Works
Strict Payroll Isolation
if (!isSelf) payroll check in HrmsAssistantController	GDPR Art. 5(1)(b) & (f) (Purpose Limitation & Confidentiality)	Blocks any manager, HR user, or peer from querying salary slips via the AI assistant—returning an immediate deterministic denial before Ollama is called.
Role-Based Read Scoping
allowedContext builder (SELF, MANAGER, HR_COMPLIANCE)	GDPR Art. 5(1)(c) (Data Minimization) & OWASP LLM02 (Sensitive Info Disclosure)	Filters employee attributes in Java before constructing the LLM system prompt. Even if a manager attempts prompt injection, restricted fields never enter the model's context window.
Human Oversight Flagging
humanEscalationRequired = true on blocked payroll requests	EU AI Act Art. 14 (Human Oversight for Annex III HR Systems)	Escalates sensitive compensation/HR boundary attempts to human payroll/HR review rather than letting an autonomous agent decide.
AI Transparency Metadata
GovernanceAudit JSON wrapper on every response	EU AI Act Art. 50 (Transparency Obligations)	Explicitly marks every AI-generated response (aiGenerated: true), attaches a disclosure notice, and logs accessDecision and dataScopeExposed.
Ephemeral HR Screening Scope
HR_BACKGROUND_CHECK_MINIMAL branch	GDPR Art. 5(1)(e) (Storage Limitation)	Exposes only verification status and role title for background checks without retaining full employee profiles in model memory.


3. Target Enterprise System Architecture (Production Roadmap)

When scaling this prototype into a production internal HRMS chat (e.g., integrated into MS Teams, Slack, or an internal Angular/React portal), the architecture expands into four isolated layers:
```mermaid
flowchart LR
subgraph Client ["1. Enterprise Client & SSO"]
UI[Internal Chat Portal / Teams] -->|OIDC / OAuth2 JWT| GW[Spring Security API Gateway]
end

    subgraph Guardrails ["2. Deterministic Policy Layer"]
        GW --> INT[Intent & Risk Classifier]
        INT -->|Payroll / Termination / Write| ESC[Human HR / Payroll Escalation]
        INT -->|Authorized Operational Read| REPO[Scoped Spring Data Projection]
    end

    subgraph Data ["3. Data & Inference Layer"]
        REPO -->|Row/Column-Level Security| DB[(PostgreSQL / Oracle HRMS)]
        REPO -->|Sanitized Context Only| LLM[Private VPC LLM / Ollama]
    end

    subgraph Governance ["4. Audit & Compliance Layer"]
        LLM --> AUD[Immutable Audit Log - Art. 12]
        ESC --> AUD
        AUD --> UI
    end
```

Key EU AI Act & Enterprise Targets for the Full System

1. Annex III High-Risk Classification (Employment & Worker Management):
   • Under the EU AI Act, AI systems used in HR (recruitment, task allocation, performance/contract decisions) are High-Risk. In production, this assistant is strictly scoped to read-only informational summarization—never automated promotion, disciplinary, or compensation decisions.
2. Cryptographic Identity via Corporate SSO (Spring Security OAuth2 Resource Server):
   • Replaces demo headers (X-Requester-Id, X-Requester-Role) with verified Jwt claims from Keycloak / Entra ID so callers cannot spoof manager roles.
3. Database-Level Column Projections (Spring Data JPA / SQL):
   • Replaces in-memory filtering with role-specific repository projections (EmployeeOperationalView vs. EmployeeSelfView) so restricted payroll columns are never fetched from Oracle/PostgreSQL on manager queries.
4. Tamper-Evident Audit Logging (EU AI Act Art. 12):
   • Persists structured audit events (timestamp, requesterId, targetEmployeeId, accessDecision, modelVersion) to an append-only audit store without logging raw sensitive PII.