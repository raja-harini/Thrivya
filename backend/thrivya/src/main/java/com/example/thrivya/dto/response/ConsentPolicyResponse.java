
package com.example.thrivya.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;

@Getter
@Builder
public class ConsentPolicyResponse {

    private Long policyId;

    private String purpose;

    private String policyVersion;

    private String noticeText;

    private Instant effectiveAt;
}
