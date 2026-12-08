package com.example.thrivya.dto.response;

import lombok.*;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ClaimImportResponse {

    private int created;
    private int alreadyClaimed;
    private int notImported;

    @Builder.Default
    private List<String> createdSkills = new ArrayList<>();

    @Builder.Default
    private List<String> notImportedReasons = new ArrayList<>();

    private String message;
}