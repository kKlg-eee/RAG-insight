package com.aisearch.memory;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LongTermMemoryRepository extends JpaRepository<LongTermMemory, Long> {
    List<LongTermMemory> findBySessionId(String sessionId);
    Optional<LongTermMemory> findBySessionIdAndKey(String sessionId, String key);
    void deleteBySessionIdAndKey(String sessionId, String key);
    void deleteBySessionId(String sessionId);
}
