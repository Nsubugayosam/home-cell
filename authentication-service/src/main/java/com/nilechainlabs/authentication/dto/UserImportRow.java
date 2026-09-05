package com.nilechainlabs.authentication.dto;

import lombok.*;

/** One row of a CSV bulk-user-import batch — same shape as {@link UserRequest} minus the
 *  fields a bulk import never sets (status, updatedBy). */
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class UserImportRow {
    private String username;
    private String email;
    private String firstName;
    private String lastName;
    private String otherName;
    private String phoneNumber;
    private String roleName;
    private String password;
    private Boolean forcePasswordChange;
}
