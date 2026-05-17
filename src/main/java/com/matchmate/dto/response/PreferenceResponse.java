package com.matchmate.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PreferenceResponse {
    private Long id;
    private Integer preferredAgeMin;
    private Integer preferredAgeMax;
    private String preferredLocation;
    private String preferredEducation;
    private String preferredProfession;
}
