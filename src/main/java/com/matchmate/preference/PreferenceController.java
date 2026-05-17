package com.matchmate.preference;

import com.matchmate.dto.ApiResponse;
import com.matchmate.dto.request.PreferenceRequest;
import com.matchmate.dto.response.PreferenceResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/preferences")
@RequiredArgsConstructor
public class PreferenceController {

    private final PreferenceService preferenceService;

    @PostMapping
    public ResponseEntity<ApiResponse<PreferenceResponse>> setPreference(
            @Valid @RequestBody PreferenceRequest request) {
        PreferenceResponse response = preferenceService.setPreference(request);
        return ResponseEntity.ok(ApiResponse.success("Preferences saved", response));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PreferenceResponse>> getMyPreference() {
        PreferenceResponse response = preferenceService.getMyPreference();
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
