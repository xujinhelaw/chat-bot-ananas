package org.ananas.chatbotbackend.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.ananas.chatbotbackend.model.Conversation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

import jakarta.annotation.PostConstruct;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

@Repository
public class FileConversationRepository {
    private static final Logger log = LoggerFactory.getLogger(FileConversationRepository.class);
    private static final String SESSIONS_DIR = "sessions";
    private static final String METADATA_FILE = "metadata.json";

    @Value("${conversation.storage.path:./data/conversations}")
    private String storagePath;

    private ObjectMapper objectMapper;
    private Path sessionsPath;
    private Path metadataPath;

    @PostConstruct
    public void init() {
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new JavaTimeModule());
        this.objectMapper.enable(SerializationFeature.INDENT_OUTPUT);
        this.objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        Path basePath = Paths.get(storagePath).toAbsolutePath();
        this.sessionsPath = basePath.resolve(SESSIONS_DIR);
        this.metadataPath = basePath.resolve(METADATA_FILE);

        try {
            Files.createDirectories(sessionsPath);
            if (!Files.exists(metadataPath)) {
                objectMapper.writeValue(metadataPath.toFile(), new ConversationMetadata());
            }
        } catch (IOException e) {
            log.error("Failed to initialize conversation storage", e);
        }
    }

    public Conversation save(Conversation conversation) {
        try {
            File sessionFile = sessionsPath.resolve(conversation.getSessionId() + ".json").toFile();
            objectMapper.writeValue(sessionFile, conversation);
            updateMetadata(conversation);
            log.info("Saved conversation: {}", conversation.getSessionId());
            return conversation;
        } catch (IOException e) {
            log.error("Failed to save conversation: {}", conversation.getSessionId(), e);
            throw new RuntimeException("Failed to save conversation", e);
        }
    }

    public Optional<Conversation> findById(String sessionId) {
        try {
            File sessionFile = sessionsPath.resolve(sessionId + ".json").toFile();
            if (sessionFile.exists()) {
                Conversation conversation = objectMapper.readValue(sessionFile, Conversation.class);
                return Optional.of(conversation);
            }
        } catch (IOException e) {
            log.error("Failed to read conversation: {}", sessionId, e);
        }
        return Optional.empty();
    }

    public List<Conversation> findAll() {
        List<Conversation> conversations = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(sessionsPath)) {
            paths.filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".json"))
                    .forEach(path -> {
                        try {
                            Conversation conv = objectMapper.readValue(path.toFile(), Conversation.class);
                            conversations.add(conv);
                        } catch (IOException e) {
                            log.warn("Failed to read conversation file: {}", path, e);
                        }
                    });
        } catch (IOException e) {
            log.error("Failed to list conversations", e);
        }
        conversations.sort((a, b) -> b.getUpdateTime().compareTo(a.getUpdateTime()));
        return conversations;
    }

    public void delete(String sessionId) {
        try {
            File sessionFile = sessionsPath.resolve(sessionId + ".json").toFile();
            if (sessionFile.exists()) {
                Files.delete(sessionFile.toPath());
                removeFromMetadata(sessionId);
                log.info("Deleted conversation: {}", sessionId);
            }
        } catch (IOException e) {
            log.error("Failed to delete conversation: {}", sessionId, e);
            throw new RuntimeException("Failed to delete conversation", e);
        }
    }

    private void updateMetadata(Conversation conversation) {
        try {
            ConversationMetadata metadata = objectMapper.readValue(metadataPath.toFile(), ConversationMetadata.class);
            metadata.updateOrAdd(conversation);
            objectMapper.writeValue(metadataPath.toFile(), metadata);
        } catch (IOException e) {
            log.warn("Failed to update metadata", e);
        }
    }

    private void removeFromMetadata(String sessionId) {
        try {
            ConversationMetadata metadata = objectMapper.readValue(metadataPath.toFile(), ConversationMetadata.class);
            metadata.remove(sessionId);
            objectMapper.writeValue(metadataPath.toFile(), metadata);
        } catch (IOException e) {
            log.warn("Failed to update metadata after delete", e);
        }
    }

    public String generateSessionId() {
        return "session_" + System.currentTimeMillis();
    }

    private static class ConversationMetadata {
        private List<ConversationSummary> sessions = new ArrayList<>();

        public List<ConversationSummary> getSessions() {
            return sessions;
        }

        public void setSessions(List<ConversationSummary> sessions) {
            this.sessions = sessions;
        }

        public void updateOrAdd(Conversation conversation) {
            sessions.removeIf(s -> s.getSessionId().equals(conversation.getSessionId()));
            sessions.add(new ConversationSummary(conversation.getSessionId(), conversation.getTitle(), conversation.getUpdateTime()));
        }

        public void remove(String sessionId) {
            sessions.removeIf(s -> s.getSessionId().equals(sessionId));
        }
    }

    private static class ConversationSummary {
        private String sessionId;
        private String title;
        private java.time.LocalDateTime updateTime;

        public ConversationSummary() {}

        public ConversationSummary(String sessionId, String title, java.time.LocalDateTime updateTime) {
            this.sessionId = sessionId;
            this.title = title;
            this.updateTime = updateTime;
        }

        public String getSessionId() { return sessionId; }
        public void setSessionId(String sessionId) { this.sessionId = sessionId; }
        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public java.time.LocalDateTime getUpdateTime() { return updateTime; }
        public void setUpdateTime(java.time.LocalDateTime updateTime) { this.updateTime = updateTime; }
    }
}