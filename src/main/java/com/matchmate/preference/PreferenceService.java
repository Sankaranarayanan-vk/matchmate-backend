package com.matchmate.preference;

import com.matchmate.dto.request.PreferenceRequest;
import com.matchmate.dto.response.PreferenceResponse;
import com.matchmate.exception.ResourceNotFoundException;
import com.matchmate.user.User;
import com.matchmate.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PreferenceService {

    private final PreferenceRepository preferenceRepository;
    private final UserRepository userRepository;

    @Transactional
    public PreferenceResponse setPreference(PreferenceRequest request) {
        User user = getCurrentUser();

        Preference preference = preferenceRepository.findByUserId(user.getId())
                .orElse(Preference.builder().user(user).build());

        preference.setPreferredAgeMin(request.getPreferredAgeMin());
        preference.setPreferredAgeMax(request.getPreferredAgeMax());
        preference.setPreferredLocation(request.getPreferredLocation());
        preference.setPreferredEducation(request.getPreferredEducation());
        preference.setPreferredProfession(request.getPreferredProfession());

        preference = preferenceRepository.save(preference);
        return mapToResponse(preference);
    }

    public PreferenceResponse getMyPreference() {
        User user = getCurrentUser();
        Preference preference = preferenceRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Preferences not set"));
        return mapToResponse(preference);
    }

    private User getCurrentUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private PreferenceResponse mapToResponse(Preference preference) {
        return PreferenceResponse.builder()
                .id(preference.getId())
                .preferredAgeMin(preference.getPreferredAgeMin())
                .preferredAgeMax(preference.getPreferredAgeMax())
                .preferredLocation(preference.getPreferredLocation())
                .preferredEducation(preference.getPreferredEducation())
                .preferredProfession(preference.getPreferredProfession())
                .build();
    }
}
