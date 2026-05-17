package com.matchmate.dto.request;

import jakarta.validation.constraints.Min;
import lombok.Data;

@Data
public class PreferenceRequest {

    @Min(value = 18, message = "Minimum age must be at least 18")
    private Integer preferredAgeMin;

    private Integer preferredAgeMax;

    private String preferredLocation;

    private String preferredEducation;

    private String preferredProfession;
}
