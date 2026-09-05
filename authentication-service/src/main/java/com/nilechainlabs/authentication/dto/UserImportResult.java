package com.nilechainlabs.authentication.dto;

import lombok.*;

import java.util.List;

/** Result of a {@code POST /users/import} batch — validate-all-then-insert-all-or-nothing,
 *  so a partially-typo'd CSV never leaves half the batch created. */
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class UserImportResult {
    private boolean success;
    private int totalRows;
    private int createdCount;
    private List<RowError> errors;

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class RowError {
        private int rowIndex;
        private String username;
        private String message;
    }
}
