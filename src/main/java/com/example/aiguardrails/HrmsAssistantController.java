package com.example.aiguardrails;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/hrms")
public class HrmsAssistantController {

    private final RestClient ollamaClient = RestClient.create("http://localhost:11434");

    // Mock HRMS Database (In-Memory for zero-setup local testing)
    public record EmployeeRecord(
            String id,
            String name,
            String roleTitle,
            String managerId,
            int remainingLeaveDays,
            String monthlySalarySlip,   // Strictly confidential (Self / HR only)
            String backgroundCheckStatus // Restricted to HR / Compliance screening
    ) {}

    private static final Map<String, EmployeeRecord> EMPLOYEE_DB = Map.of(
            "EMP-101", new EmployeeRecord("EMP-101", "Alice Janssens", "Senior Java Developer", "MGR-201", 14, "€4,850 Gross / €3,120 Net (Nov 2026)", "VERIFIED (2023-04)"),
            "EMP-102", new EmployeeRecord("EMP-102", "Marc Peeters", "Cloud Engineer", "MGR-201", 9, "€4,400 Gross / €2,890 Net (Nov 2026)", "PENDING_CERT_CHECK")
    );

    public record HrmsQueryRequest(String targetEmployeeId, String question) {}

    public record GovernanceAudit(
            boolean aiGenerated,
            String disclosureNotice,
            String accessDecision,
            String dataScopeExposed,
            boolean humanEscalationRequired
    ) {}

    public record HrmsQueryResponse(String answer, GovernanceAudit governance) {}

    @PostMapping("/query")
    public HrmsQueryResponse queryEmployeeData(
            @RequestHeader("X-Requester-Id") String requesterId,
            @RequestHeader("X-Requester-Role") String requesterRole, // EMPLOYEE, MANAGER, HR_COMPLIANCE
            @RequestBody HrmsQueryRequest request) {

        EmployeeRecord emp = EMPLOYEE_DB.get(request.targetEmployeeId());
        if (emp == null) {
            return new HrmsQueryResponse("Employee record not found.",
                    new GovernanceAudit(false, "N/A", "DENIED_NOT_FOUND", "NONE", false));
        }

        String lowerQuestion = request.question().toLowerCase();
        boolean isSelf = requesterId.equals(emp.id());
        boolean isDirectManager = "MANAGER".equalsIgnoreCase(requesterRole) && requesterId.equals(emp.managerId());
        boolean isHrCompliance = "HR_COMPLIANCE".equalsIgnoreCase(requesterRole);

        // 1. Deterministic Hard Block: Only Employee (Self) can view salary slips via assistant
        if (lowerQuestion.contains("salary") || lowerQuestion.contains("payslip") || lowerQuestion.contains("pay")) {
            if (!isSelf) {
                return new HrmsQueryResponse(
                        "Access Denied: Salary slips are strictly confidential under GDPR and can only be accessed by the employee.",
                        new GovernanceAudit(false, "EU AI Act Art. 50 / GDPR Art. 5", "BLOCKED_CONFIDENTIAL_PAYROLL", "NONE", true)
                );
            }
        }

        // 2. Deterministic Scope Filtering: Build ONLY the context this caller is legally allowed to see
        String allowedContext;
        String scopeLabel;

        if (isSelf) {
            allowedContext = String.format("Name: %s, Role: %s, Leave Balance: %d days, Latest Payslip: %s",
                    emp.name(), emp.roleTitle(), emp.remainingLeaveDays(), emp.monthlySalarySlip());
            scopeLabel = "SELF_FULL_RECORD";
        } else if (isDirectManager) {
            // Manager sees operational role & leave balance ONLY — salary & background details stripped before LLM!
            allowedContext = String.format("Name: %s, Role: %s, Leave Balance: %d days (Salary & background records withheld)",
                    emp.name(), emp.roleTitle(), emp.remainingLeaveDays());
            scopeLabel = "MANAGER_OPERATIONAL_ONLY";
        } else if (isHrCompliance) {
            // Background screening sees verification status & dates ONLY — salary stripped, zero retention
            allowedContext = String.format("Name: %s, Role: %s, Background Verification: %s (Retention: ephemeral session only)",
                    emp.name(), emp.roleTitle(), emp.backgroundCheckStatus());
            scopeLabel = "HR_BACKGROUND_CHECK_MINIMAL";
        } else {
            return new HrmsQueryResponse(
                    "Access Denied: You do not have authorization to view this employee's HR record.",
                    new GovernanceAudit(false, "EU AI Act Art. 50 / RBAC Guardrail", "DENIED_UNAUTHORIZED", "NONE", false)
            );
        }

        // 3. Call local Ollama using ONLY the pre-filtered, GDPR-safe context
        String systemPrompt = """
                You are an EU-compliant HRMS Assistant. Answer in 1-2 short sentences using ONLY the authorized employee record provided below.
                Do not guess or invent missing fields. If a field is withheld, state that it is restricted by privacy policy.
                Authorized Record: %s
                """.formatted(allowedContext);

        Map<String, Object> payload = Map.of(
                "model", "llama3.2",
                "stream", false,
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", request.question())
                )
        );

        Map<?, ?> response = ollamaClient.post()
                .uri("/api/chat")
                .body(payload)
                .retrieve()
                .body(Map.class);

        Map<?, ?> message = (Map<?, ?>) response.get("message");
        String reply = message != null ? String.valueOf(message.get("content")) : "Unable to process HR request.";

        return new HrmsQueryResponse(
                reply,
                new GovernanceAudit(
                        true,
                        "AI-Generated Response (EU AI Act Art. 50 Disclosure).",
                        "ALLOWED_" + scopeLabel,
                        scopeLabel,
                        false
                )
        );
    }
}