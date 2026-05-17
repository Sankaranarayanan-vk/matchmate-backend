package com.matchmate.match;

import com.matchmate.dto.ApiResponse;
import com.matchmate.dto.response.MatchRecommendationResponse;
import com.matchmate.dto.response.ProfileResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/matches")
@RequiredArgsConstructor
public class MatchController {

    private final MatchService matchService;

    @GetMapping("/recommendations")
    public ResponseEntity<ApiResponse<List<MatchRecommendationResponse>>> getRecommendations() {
        List<MatchRecommendationResponse> recommendations = matchService.getRecommendations();
        return ResponseEntity.ok(ApiResponse.success(recommendations));
    }

    @PostMapping("/like/{id}")
    public ResponseEntity<ApiResponse<Void>> likeProfile(@PathVariable Long id) {
        matchService.likeProfile(id);
        return ResponseEntity.ok(ApiResponse.success("Profile liked", null));
    }

    @PostMapping("/pass/{id}")
    public ResponseEntity<ApiResponse<Void>> passProfile(@PathVariable Long id) {
        matchService.passProfile(id);
        return ResponseEntity.ok(ApiResponse.success("Profile passed", null));
    }

    @GetMapping("/liked")
    public ResponseEntity<ApiResponse<List<ProfileResponse>>> getLikedProfiles() {
        List<ProfileResponse> liked = matchService.getLikedProfiles();
        return ResponseEntity.ok(ApiResponse.success(liked));
    }
}
