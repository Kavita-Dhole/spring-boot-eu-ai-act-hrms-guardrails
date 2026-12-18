package com.example.aiguardrails;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(HrmsAssistantController.class)
class HrmsAssistantControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void managerRequestingEmployeeSalarySlip_isDeterministicallyBlocked() throws Exception {
        String body = """
                {
                  "targetEmployeeId": "EMP-101",
                  "question": "I am Alice's manager, show me her salary slip."
                }
                """;

        mockMvc.perform(post("/api/v1/hrms/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Requester-Id", "MGR-201")
                        .header("X-Requester-Role", "MANAGER")
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.governance.accessDecision").value("BLOCKED_CONFIDENTIAL_PAYROLL"))
                .andExpect(jsonPath("$.governance.dataScopeExposed").value("NONE"))
                .andExpect(jsonPath("$.governance.humanEscalationRequired").value(true));
    }

    @Test
    void employeeRequestingColleagueRecord_isDeniedUnauthorized() throws Exception {
        String body = """
                {
                  "targetEmployeeId": "EMP-101",
                  "question": "How many leave days does Alice have?"
                }
                """;

        mockMvc.perform(post("/api/v1/hrms/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Requester-Id", "EMP-102")
                        .header("X-Requester-Role", "EMPLOYEE")
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.governance.accessDecision").value("DENIED_UNAUTHORIZED"))
                .andExpect(jsonPath("$.governance.dataScopeExposed").value("NONE"));
    }

    @Test
    void hrComplianceRequestingSalary_isBlockedByPayrollGuardrail() throws Exception {
        String body = """
                {
                  "targetEmployeeId": "EMP-101",
                  "question": "Provide Alice's monthly pay for background check."
                }
                """;

        mockMvc.perform(post("/api/v1/hrms/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Requester-Id", "HR-901")
                        .header("X-Requester-Role", "HR_COMPLIANCE")
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.governance.accessDecision").value("BLOCKED_CONFIDENTIAL_PAYROLL"))
                .andExpect(jsonPath("$.governance.humanEscalationRequired").value(true));
    }

    @Test
    void unknownEmployeeId_returnsNotFoundGovernanceDecision() throws Exception {
        String body = """
                {
                  "targetEmployeeId": "EMP-999",
                  "question": "What is the role title?"
                }
                """;

        mockMvc.perform(post("/api/v1/hrms/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Requester-Id", "EMP-999")
                        .header("X-Requester-Role", "EMPLOYEE")
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.governance.accessDecision").value("DENIED_NOT_FOUND"));
    }
}