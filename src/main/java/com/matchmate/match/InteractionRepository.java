package com.matchmate.match;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface InteractionRepository extends JpaRepository<Interaction, Long> {

    Optional<Interaction> findBySenderIdAndReceiverId(Long senderId, Long receiverId);

    List<Interaction> findBySenderIdAndInteractionType(Long senderId, InteractionType type);

    List<Interaction> findBySenderId(Long senderId);
}
