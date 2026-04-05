package org.ananas.chatbotbackend.controller;

import org.ananas.chatbotbackend.model.Conversation;
import org.ananas.chatbotbackend.service.ConversationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/conversations")
@CrossOrigin(origins = "*")
public class ConversationController {

    @Autowired
    private ConversationService conversationService;

    @PostMapping
    public Conversation createConversation(@RequestBody Map<String, String> request) {
        String title = request.get("title");
        return conversationService.createConversation(title);
    }

    @GetMapping
    public List<Conversation> getAllConversations() {
        return conversationService.getAllConversations();
    }

    @GetMapping("/{sessionId}")
    public Conversation getConversation(@PathVariable String sessionId) {
        return conversationService.getConversation(sessionId)
                .orElseThrow(() -> new RuntimeException("Conversation not found"));
    }

    @DeleteMapping("/{sessionId}")
    public void deleteConversation(@PathVariable String sessionId) {
        conversationService.deleteConversation(sessionId);
    }

    @PutMapping("/{sessionId}/title")
    public Conversation updateTitle(@PathVariable String sessionId, @RequestBody Map<String, String> request) {
        String title = request.get("title");
        return conversationService.updateTitle(sessionId, title);
    }
}