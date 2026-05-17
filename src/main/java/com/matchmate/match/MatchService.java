package com.matchmate.match;

import com.matchmate.dto.response.MatchRecommendationResponse;
import com.matchmate.dto.response.ProfileResponse;
import com.matchmate.exception.BadRequestException;
import com.matchmate.exception.ResourceNotFoundException;
import com.matchmate.preference.Preference;
import com.matchmate.preference.PreferenceRepository;
import com.matchmate.profile.Profile;
import com.matchmate.profile.ProfileRepository;
import com.matchmate.user.User;
import com.matchmate.user.UserRepository;
import com.matchmate.user.UserStatus;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class MatchService {

    private final ProfileRepository profileRepository;
    private final PreferenceRepository preferenceRepository;
    private final InteractionRepository interactionRepository;
    private final UserRepository userRepository;
    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${app.recommendations.cache-ttl:1800}")
    private long cacheTtl;

    @Value("${app.recommendations.max-results:10}")
    private int maxResults;

    private static final String CACHE_KEY_PREFIX = "match_recommendations:";

    public List<MatchRecommendationResponse> getRecommendations() {
        User currentUser = getCurrentUser();
        String cacheKey = CACHE_KEY_PREFIX + currentUser.getId();

        // Try Redis cache first
        try {
            Object cached = redisTemplate.opsForValue().get(cacheKey);
            if (cached != null) {
                log.debug("Cache hit for user {}", currentUser.getId());
                return objectMapper.convertValue(cached,
                        new TypeReference<List<MatchRecommendationResponse>>() {});
            }
        } catch (Exception e) {
            log.warn("Redis read failed, generating fresh recommendations: {}", e.getMessage());
        }

        // Generate fresh recommendations
        List<MatchRecommendationResponse> recommendations = generateRecommendations(currentUser);

        // Cache in Redis
        try {
            redisTemplate.opsForValue().set(cacheKey, recommendations, cacheTtl, TimeUnit.SECONDS);
            log.debug("Cached recommendations for user {}", currentUser.getId());
        } catch (Exception e) {
            log.warn("Redis write failed, skipping cache: {}", e.getMessage());
        }

        return recommendations;
    }

    @Transactional
    public void likeProfile(Long receiverId) {
        interact(receiverId, InteractionType.LIKE);
    }

    @Transactional
    public void passProfile(Long receiverId) {
        interact(receiverId, InteractionType.PASS);
    }

    public List<ProfileResponse> getLikedProfiles() {
        User currentUser = getCurrentUser();
        List<Interaction> likes = interactionRepository
                .findBySenderIdAndInteractionType(currentUser.getId(), InteractionType.LIKE);

        return likes.stream()
                .map(interaction -> {
                    Profile profile = profileRepository
                            .findByUserId(interaction.getReceiver().getId())
                            .orElse(null);
                    if (profile == null) return null;
                    return mapProfileToResponse(profile);
                })
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    private void interact(Long receiverId, InteractionType type) {
        User sender = getCurrentUser();

        if (sender.getId().equals(receiverId)) {
            throw new BadRequestException("Cannot interact with yourself");
        }

        User receiver = userRepository.findById(receiverId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Optional<Interaction> existing = interactionRepository
                .findBySenderIdAndReceiverId(sender.getId(), receiverId);

        if (existing.isPresent()) {
            Interaction interaction = existing.get();
            interaction.setInteractionType(type);
            interactionRepository.save(interaction);
        } else {
            Interaction interaction = Interaction.builder()
                    .sender(sender)
                    .receiver(receiver)
                    .interactionType(type)
                    .build();
            interactionRepository.save(interaction);
        }

        // Invalidate cache on new interaction
        try {
            redisTemplate.delete(cacheKey(sender.getId()));
        } catch (Exception e) {
            log.warn("Failed to invalidate cache: {}", e.getMessage());
        }
    }

    private String cacheKey(Long userId) {
        return CACHE_KEY_PREFIX + userId;
    }

    private List<MatchRecommendationResponse> generateRecommendations(User currentUser) {
        Profile myProfile = profileRepository.findByUserId(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Create a profile first to get recommendations"));

        Preference myPreference = preferenceRepository.findByUserId(currentUser.getId())
                .orElse(null);

        // Get IDs of users already interacted with
        Set<Long> interactedIds = interactionRepository.findBySenderId(currentUser.getId())
                .stream()
                .map(i -> i.getReceiver().getId())
                .collect(Collectors.toSet());
        interactedIds.add(currentUser.getId());

        // Get all candidate profiles (exclude self + already interacted)
        List<Profile> candidates = profileRepository.findAll().stream()
                .filter(p -> !interactedIds.contains(p.getUser().getId()))
                .filter(p -> p.getUser().getStatus() == UserStatus.ACTIVE)
                .collect(Collectors.toList());

        // Score each candidate and sort by compatibility
        return candidates.stream()
                .map(candidate -> {
                    double score = calculateCompatibility(myProfile, myPreference, candidate);
                    return MatchRecommendationResponse.builder()
                            .userId(candidate.getUser().getId())
                            .name(candidate.getName())
                            .age(candidate.getAge())
                            .gender(candidate.getGender() != null ? candidate.getGender().name() : null)
                            .profession(candidate.getProfession())
                            .education(candidate.getEducation())
                            .location(candidate.getLocation())
                            .bio(candidate.getBio())
                            .interests(candidate.getInterests())
                            .compatibilityScore(Math.round(score * 100.0) / 100.0)
                            .build();
                })
                .sorted(Comparator.comparingDouble(MatchRecommendationResponse::getCompatibilityScore).reversed())
                .limit(maxResults)
                .collect(Collectors.toList());
    }

    /**
     * Weighted compatibility algorithm:
     *  - Age match:       25 points (within preferred range)
     *  - Location match:  25 points (matches preference or same as user)
     *  - Education match: 20 points
     *  - Profession match:15 points
     *  - Shared interests:15 points (proportional to overlap)
     *  Total possible:   100 points
     */
    private double calculateCompatibility(Profile myProfile, Preference preference, Profile candidate) {
        double score = 0;

        // Age match (25 points)
        if (preference != null && candidate.getAge() != null) {
            Integer min = preference.getPreferredAgeMin();
            Integer max = preference.getPreferredAgeMax();
            if (min != null && max != null) {
                if (candidate.getAge() >= min && candidate.getAge() <= max) {
                    score += 25;
                }
            } else {
                score += 12.5; // No preference set — partial score
            }
        }

        // Location match (25 points)
        if (preference != null && preference.getPreferredLocation() != null
                && candidate.getLocation() != null) {
            if (candidate.getLocation().equalsIgnoreCase(preference.getPreferredLocation())) {
                score += 25;
            }
        } else if (myProfile.getLocation() != null && candidate.getLocation() != null
                && myProfile.getLocation().equalsIgnoreCase(candidate.getLocation())) {
            score += 15; // Same location as user, partial score
        }

        // Education match (20 points)
        if (preference != null && preference.getPreferredEducation() != null
                && candidate.getEducation() != null) {
            if (candidate.getEducation().equalsIgnoreCase(preference.getPreferredEducation())) {
                score += 20;
            }
        }

        // Profession match (15 points)
        if (preference != null && preference.getPreferredProfession() != null
                && candidate.getProfession() != null) {
            if (candidate.getProfession().equalsIgnoreCase(preference.getPreferredProfession())) {
                score += 15;
            }
        }

        // Shared interests (15 points)
        if (myProfile.getInterests() != null && candidate.getInterests() != null) {
            Set<String> myInterests = Arrays.stream(myProfile.getInterests().toLowerCase().split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .collect(Collectors.toSet());
            Set<String> theirInterests = Arrays.stream(candidate.getInterests().toLowerCase().split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .collect(Collectors.toSet());

            if (!myInterests.isEmpty()) {
                long shared = myInterests.stream().filter(theirInterests::contains).count();
                score += (double) shared / myInterests.size() * 15;
            }
        }

        return score;
    }

    private User getCurrentUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private ProfileResponse mapProfileToResponse(Profile profile) {
        return ProfileResponse.builder()
                .id(profile.getId())
                .userId(profile.getUser().getId())
                .name(profile.getName())
                .age(profile.getAge())
                .gender(profile.getGender() != null ? profile.getGender().name() : null)
                .profession(profile.getProfession())
                .education(profile.getEducation())
                .location(profile.getLocation())
                .bio(profile.getBio())
                .interests(profile.getInterests())
                .build();
    }
}
