
package com.example.thrivya.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;

@Getter
@Builder
public class ConsentStatusResponse {

    private Long policyId;

    private String purpose;

    private String policyVersion;

    private boolean consentGranted;

    private String consentStatus;

    private Long latestEventId;

    private Instant latestEventAt;

    private String latestEventSource;
}
