package com.matchmate.profile;

import com.matchmate.dto.request.ProfileRequest;
import com.matchmate.dto.response.ProfileResponse;
import com.matchmate.exception.DuplicateResourceException;
import com.matchmate.exception.ResourceNotFoundException;
import com.matchmate.user.User;
import com.matchmate.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProfileService {

    private final ProfileRepository profileRepository;
    private final UserRepository userRepository;

    @Transactional
    public ProfileResponse createProfile(ProfileRequest request) {
        User user = getCurrentUser();

        if (profileRepository.findByUserId(user.getId()).isPresent()) {
            throw new DuplicateResourceException("Profile already exists");
        }

        Profile profile = Profile.builder()
                .user(user)
                .name(request.getName())
                .age(request.getAge())
                .gender(Gender.valueOf(request.getGender().toUpperCase()))
                .profession(request.getProfession())
                .education(request.getEducation())
                .location(request.getLocation())
                .bio(request.getBio())
                .interests(request.getInterests())
                .build();

        profile = profileRepository.save(profile);
        return mapToResponse(profile);
    }

    @Transactional
    public ProfileResponse updateProfile(ProfileRequest request) {
        User user = getCurrentUser();

        Profile profile = profileRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Profile not found"));

        profile.setName(request.getName());
        profile.setAge(request.getAge());
        profile.setGender(Gender.valueOf(request.getGender().toUpperCase()));
        profile.setProfession(request.getProfession());
        profile.setEducation(request.getEducation());
        profile.setLocation(request.getLocation());
        profile.setBio(request.getBio());
        profile.setInterests(request.getInterests());

        profile = profileRepository.save(profile);
        return mapToResponse(profile);
    }

    public ProfileResponse getMyProfile() {
        User user = getCurrentUser();
        Profile profile = profileRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Profile not found"));
        return mapToResponse(profile);
    }

    public ProfileResponse getProfileByUserId(Long userId) {
        Profile profile = profileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Profile not found"));
        return mapToResponse(profile);
    }

    @Transactional
    public void deleteMyProfile() {
        User user = getCurrentUser();
        profileRepository.deleteByUserId(user.getId());
    }

    private User getCurrentUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private ProfileResponse mapToResponse(Profile profile) {
        return ProfileResponse.builder()
                .id(profile.getId())
                .userId(profile.getUser().getId())
                .name(profile.getName())
                .age(profile.getAge())
                .gender(profile.getGender().name())
                .profession(profile.getProfession())
                .education(profile.getEducation())
                .location(profile.getLocation())
                .bio(profile.getBio())
                .interests(profile.getInterests())
                .build();
    }
}
