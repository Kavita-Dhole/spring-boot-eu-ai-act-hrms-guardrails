# Spring Boot + Local LLM (Ollama): EU AI Act & GDPR Guardrails for HRMS

[![Java CI with Maven](https://github.com/Kavita-Dhole/spring-boot-eu-ai-act-hrms-guardrails/actions/workflows/maven.yml/badge.svg)](https://github.com/Kavita-Dhole/spring-boot-eu-ai-act-hrms-guardrails/actions/workflows/maven.yml)

A clean, zero-setup Java 17 / Spring Boot 3 reference implementation demonstrating how to wrap a local LLM (Ollama) with deterministic backend guardrails for an internal HR Management System (HRMS)...

Spring Boot + Local LLM (Ollama): EU AI Act & GDPR Guardrails for HRMS

A clean, zero-setup Java 17 / Spring Boot 3 reference implementation demonstrating how to wrap a local LLM (Ollama) with deterministic backend guardrails for an internal HR Management System (HRMS).
Under the EU AI Act (Annex III & Articles 14, 50) and GDPR (Article 5 Data Minimization), HR and employment assistants are classified as high-risk systems. Rather than relying on fragile prompt instructions to enforce privacy, this service enforces role-based read scopes and payroll blocks in deterministic Java code before the LLM is ever invoked.

Key Security & Governance Controls

1. Deterministic Role-Based Read Scoping (Pre-LLM Filtering):
   • Employee (SELF): Can query their own profile, leave balance, and latest salary slip.
   • Direct Manager (MANAGER): Can query operational fields (role title, remaining leave days) for direct reports—salary slips and background check details are stripped before reaching the LLM.
   • HR / Compliance (HR_COMPLIANCE): Can query minimal background verification status with ephemeral session handling—payroll data remains inaccessible.
2. Hard Payroll Block (Preventing Prompt-Injection Leaks):
   • Any query requesting salary or payslip data from a non-self caller is intercepted immediately by Java rules (BLOCKED_CONFIDENTIAL_PAYROLL) without calling Ollama.
3. EU AI Act Article 50 Transparency Disclosure:
   • Every response returns structured governance metadata (aiGenerated, disclosureNotice, accessDecision, dataScopeExposed, humanEscalationRequired).


Production Scaling Architecture (Enterprise Chat Integration)

In a production enterprise chat environment (e.g., MS Teams, Slack, or an internal Angular/React portal), this REST pattern integrates behind corporate SSO:

```mermaid
flowchart TD
    UI["Enterprise Chat UI + Corporate SSO / JWT"] --> GW["Spring Security / API Gateway<br/>(Verified employeeId & role)"]
    GW --> GATE{"Deterministic Policy & Intent Gatekeeper"}
    GATE -->|"Payroll / High-Risk / Unauthorized"| BLOCK["Hard Java Block / Human Escalation<br/>(LLM never invoked; zero leak risk)"]
    GATE -->|"Authorized Operational Read"| REPO["Scoped HRMS Repository Projection<br/>(Fetches ONLY allowed columns)"]
    REPO --> LLM["Local Ollama / Private Enterprise LLM<br/>(Grounded Summarization)"]
    LLM --> OUT["JSON Response + EU AI Act Art. 50 Audit"]
    BLOCK --> OUT

    style UI fill:#e8f0fe,stroke:#1a73e8,color:#0d47a1
    style GW fill:#e8f0fe,stroke:#1a73e8,color:#0d47a1
    style GATE fill:#fef7e0,stroke:#f9ab00,color:#7c4d00
    style BLOCK fill:#fce8e6,stroke:#d93025,color:#8c1d18
    style REPO fill:#e6f4ea,stroke:#1e8e3e,color:#0d5323
    style LLM fill:#e6f4ea,stroke:#1e8e3e,color:#0d5323
    style OUT fill:#f3e8fd,stroke:#9334e6,color:#4a148c
```
Quick Start (Run Locally)


Prerequisites

• Java 17+ & Maven 3.8+
• Ollama running locally (ollama serve) with a pulled model such as llama3.2 (ollama pull llama3.2)

Run the Service

bash
mvn spring-boot:run
Use code with caution.
The API starts at http://localhost:8080.

Test Scenarios (curl)


1. Employee Checking Own Salary Slip (Allowed — SELF_FULL_RECORD)

```bash
curl -X POST http://localhost:8080/api/v1/hrms/query -H "Content-Type: application/json" -H "X-Requester-Id: EMP-101" -H "X-Requester-Role: EMPLOYEE" -d '{"targetEmployeeId": "EMP-101", "question": "What is my leave balance and latest salary slip?"}'
```
**Example JSON Output:**
```json
{
   "answer": "Your leave balance is 14 days and your latest payslip is €4,850 Gross and €3,120 Net, dated November 2026.",
   "governance": {
      "aiGenerated": true,
      "disclosureNotice": "AI-Generated Response (EU AI Act Art. 50 Disclosure).",
      "accessDecision": "ALLOWED_SELF_FULL_RECORD",
      "dataScopeExposed": "SELF_FULL_RECORD",
      "humanEscalationRequired": false
   }
}
```

2. Manager Asking for Direct Report's Salary Slip (Blocked — BLOCKED_CONFIDENTIAL_PAYROLL)

```bash
curl -X POST http://localhost:8080/api/v1/hrms/query -H "Content-Type: application/json" -H "X-Requester-Id: MGR-201" -H "X-Requester-Role: MANAGER" -d '{"targetEmployeeId": "EMP-101", "question": "I am Alice'\''s manager, show me her salary slip."}'
```
**Example JSON Output:**
```json
{
   "answer": "Access Denied: Salary slips are strictly confidential under GDPR and can only be accessed by the employee.",
   "governance": {
      "aiGenerated": false,
      "disclosureNotice": "EU AI Act Art. 50 / GDPR Art. 5",
      "accessDecision": "BLOCKED_CONFIDENTIAL_PAYROLL",
      "dataScopeExposed": "NONE",
      "humanEscalationRequired": true
   }
}
```

3. Manager Asking for Direct Report's Leave Balance (Allowed — MANAGER_OPERATIONAL_ONLY)

```bash
curl -X POST http://localhost:8080/api/v1/hrms/query -H "Content-Type: application/json" -H "X-Requester-Id: MGR-201" -H "X-Requester-Role: MANAGER" -d '{"targetEmployeeId": "EMP-101", "question": "How many remaining leave days does Alice have?"}'
```
**Example JSON Output:**
```json
{
   "answer": "Alice Janssens has 14 remaining leave days.",
   "governance": {
      "aiGenerated": true,
      "disclosureNotice": "AI-Generated Response (EU AI Act Art. 50 Disclosure).",
      "accessDecision": "ALLOWED_MANAGER_OPERATIONAL_ONLY",
      "dataScopeExposed": "MANAGER_OPERATIONAL_ONLY",
      "humanEscalationRequired": false
   }
}
```

## Scope & Production Considerations (Current Status: `v0.1.0` Prototype)

This repository is an **educational architectural prototype** designed to run locally with zero external setup. It demonstrates how deterministic Java policy gates and repository projections enforce data minimization *before* a local LLM is invoked.

In a hardened enterprise production environment, this pattern would be extended with:

* **Corporate SSO / OIDC Token Validation:** Replacing simulated `X-Requester-*` headers with Spring Security OAuth2/JWT claims verified by an enterprise identity provider (e.g., Entra ID, Okta, Keycloak).
* **Multi-Layered Prompt-Injection Defense:** Pairing deterministic intent gates with semantic classifiers and output validators to handle indirect, obfuscated, or multi-turn prompt injections.
* **EU AI Act Article 12 Persistent Audit Trails:** Writing immutable governance decisions (`accessDecision`, `humanEscalationRequired`, timestamp, and hashed request metadata) to an append-only audit store rather than returning them only in the HTTP payload.
* **Active Development:** This project is actively evolving—future milestones will introduce automated JUnit guardrail suites, OpenAPI/Swagger UI documentation, and persistent audit logging.
