package com.matchmate.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MatchRecommendationResponse implements Serializable {
    private Long userId;
    private String name;
    private Integer age;
    private String gender;
    private String profession;
    private String education;
    private String location;
    private String bio;
    private String interests;
    private Double compatibilityScore;
}
