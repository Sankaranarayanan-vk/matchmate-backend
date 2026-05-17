package com.matchmate.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ProfileRequest {

    @NotBlank(message = "Name is required")
    private String name;

    @NotNull(message = "Age is required")
    @Min(value = 18, message = "Must be at least 18")
    @Max(value = 100, message = "Age must be realistic")
    private Integer age;

    @NotBlank(message = "Gender is required")
    private String gender;

    private String profession;
    private String education;
    private String location;
    private String bio;
    private String interests;
}
