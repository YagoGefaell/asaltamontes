package io.github.yagogefaell.asaltamontes.admin.dto;

import jakarta.validation.constraints.Size;

/** T46 follow-up (D-044): the user directory search, in a body so the text never reaches an access log. */
public record AdminUserSearchDto(@Size(max = 100) String q, @Size(max = 30) String status, @Size(max = 200) String cursor) {
}
