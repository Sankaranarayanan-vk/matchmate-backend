package com.matchmate.admin;

import com.matchmate.dto.response.AdminUserResponse;
import com.matchmate.exception.ResourceNotFoundException;
import com.matchmate.profile.Profile;
import com.matchmate.profile.ProfileRepository;
import com.matchmate.user.User;
import com.matchmate.user.UserRepository;
import com.matchmate.user.UserStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminService {

    private final UserRepository userRepository;
    private final ProfileRepository profileRepository;

    public List<AdminUserResponse> getAllUsers() {
        return userRepository.findAll().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public void banUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        user.setStatus(UserStatus.BANNED);
        userRepository.save(user);
    }

    @Transactional
    public void deactivateUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        user.setStatus(UserStatus.DEACTIVATED);
        userRepository.save(user);
    }

    @Transactional
    public void deleteProfile(Long userId) {
        profileRepository.deleteByUserId(userId);
    }

    private AdminUserResponse mapToResponse(User user) {
        String profileName = profileRepository.findByUserId(user.getId())
                .map(Profile::getName)
                .orElse(null);

        return AdminUserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .role(user.getRole().name())
                .status(user.getStatus().name())
                .createdAt(user.getCreatedAt())
                .profileName(profileName)
                .build();
    }
}
