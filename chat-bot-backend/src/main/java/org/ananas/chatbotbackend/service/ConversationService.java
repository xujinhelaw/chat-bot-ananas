package org.ananas.chatbotbackend.service;

import org.ananas.chatbotbackend.model.Conversation;
import org.ananas.chatbotbackend.model.Message;
import org.ananas.chatbotbackend.repository.FileConversationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class ConversationService {

    @Autowired
    private FileConversationRepository repository;

    public Conversation createConversation(String title) {
        String sessionId = repository.generateSessionId();
        Conversation conversation = new Conversation(sessionId, title != null ? title : "新会话");
        return repository.save(conversation);
    }

    public Optional<Conversation> getConversation(String sessionId) {
        return repository.findById(sessionId);
    }

    public List<Conversation> getAllConversations() {
        return repository.findAll();
    }

    public Conversation addMessage(String sessionId, Message message) {
        Optional<Conversation> opt = repository.findById(sessionId);
        if (opt.isPresent()) {
            Conversation conversation = opt.get();
            conversation.addMessage(message);
            
            if (conversation.getTitle() == null || conversation.getTitle().equals("新会话")) {
                if (!conversation.getMessages().isEmpty()) {
                    String firstUserMsg = conversation.getMessages().stream()
                            .filter(m -> "user".equals(m.getRole()))
                            .findFirst()
                            .map(m -> m.getContent())
                            .orElse("新会话");
                    conversation.setTitle(firstUserMsg.length() > 20 ? firstUserMsg.substring(0, 20) + "..." : firstUserMsg);
                }
            }
            
            return repository.save(conversation);
        }
        throw new RuntimeException("Conversation not found: " + sessionId);
    }

    public void deleteConversation(String sessionId) {
        repository.delete(sessionId);
    }

    public Conversation updateTitle(String sessionId, String title) {
        Optional<Conversation> opt = repository.findById(sessionId);
        if (opt.isPresent()) {
            Conversation conversation = opt.get();
            conversation.setTitle(title);
            return repository.save(conversation);
        }
        throw new RuntimeException("Conversation not found: " + sessionId);
    }
}