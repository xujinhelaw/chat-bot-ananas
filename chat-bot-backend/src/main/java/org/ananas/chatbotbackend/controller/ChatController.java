package org.ananas.chatbotbackend.controller;

import org.ananas.chatbotbackend.model.Conversation;
import org.ananas.chatbotbackend.model.Message;
import org.ananas.chatbotbackend.service.ConversationService;
import org.ananas.rag.service.SearchService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

@RestController
@CrossOrigin(origins = "*")
public class ChatController {
    private static final Logger log = LoggerFactory.getLogger(ChatController.class);

    @Autowired
    private ChatClient chatClient;

    @Autowired
    private ConfigController configController;

    @Autowired
    private SearchService searchService;

    @Autowired
    private ConversationService conversationService;

    @Autowired(required = false)
    private ToolCallbackProvider toolCallbackProvider;

    @PostMapping("/api/chat")
    public String chat(@RequestBody Map<String, String> request) {
        String sessionId = request.get("sessionId");
        String userMessage = request.get("message");
        
        String fullPrompt = buildPrompt(sessionId, userMessage);
        
        String aiResponse = chatClient.prompt()
                .user(fullPrompt)
                .call()
                .content();
        
        if (sessionId != null && !sessionId.isEmpty()) {
            saveMessages(sessionId, userMessage, aiResponse);
        }
        
        return aiResponse;
    }

    @PostMapping(value = "/api/chat-stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> chatStream(@RequestBody Map<String, String> request) {
        String sessionId = request.get("sessionId");
        String userMessage = request.get("message");
        
        String fullPrompt = buildPrompt(sessionId, userMessage);
        
        AtomicReference<String> fullResponse = new AtomicReference<>("");
        
        Flux<String> flux;
        if (configController.isMcpEnabled()) {
            flux = chatClient.prompt()
                    .user(fullPrompt)
                    .tools(toolCallbackProvider.getToolCallbacks())
                    .stream()
                    .content();
        } else {
            flux = chatClient.prompt()
                    .user(fullPrompt)
                    .stream()
                    .content();
        }
        
        if (sessionId != null && !sessionId.isEmpty()) {
            final String finalUserMessage = userMessage;
            flux = flux.doOnNext(chunk -> fullResponse.updateAndGet(r -> r + chunk))
                    .doOnComplete(() -> {
                        String response = fullResponse.get();
                        saveMessages(sessionId, finalUserMessage, response);
                    });
        }
        
        return flux.doOnNext(chunk -> log.info("Emitting chunk: #{}#", chunk))
                .doOnSubscribe(s -> log.info("Subscription started"))
                .doOnComplete(() -> log.info("Flux completed"));
    }

    private String buildPrompt(String sessionId, String userMessage) {
        String historyContext = "";
        String notThinkContent = "";
        
        if (sessionId != null && !sessionId.isEmpty()) {
            Optional<Conversation> optConv = conversationService.getConversation(sessionId);
            if (optConv.isPresent()) {
                Conversation conv = optConv.get();
                if (conv.getMessages() != null && !conv.getMessages().isEmpty()) {
                    StringBuilder history = new StringBuilder();
                    for (Message msg : conv.getMessages()) {
                        String role = "user".equals(msg.getRole()) ? "用户" : "助手";
                        history.append(role).append(": ").append(msg.getContent()).append("\n");
                    }
                    historyContext = "以下是之前的对话历史:\n" + history.toString() + "\n";
                }
            }
        }
        
        if (!configController.isThinkEnabled()) {
            notThinkContent = "请直接回答问题，不要解释、不要推理、不要引用来源，只输出答案。";
        }
        
        String context = "";
        if (configController.isRagEnabled()) {
            context = searchService.getConcatContent(userMessage);
        }
        
        String prompt;
        if (configController.isRagEnabled()) {
            prompt = """
                    %s
                    你是一个智能助手，请根据以下提供的上下文信息回答问题,上下文可能为空。%s
                    如果没有明确的答案，请直接回答"我不知道"。
                    
                    上下文:
                    %s
                    
                    问题:
                    %s
                    """.formatted(historyContext, notThinkContent, context, userMessage);
        } else {
            prompt = """
                    %s
                    你是一个智能助手，请回答下面的问题。%s
                    
                    问题:
                    %s
                    """.formatted(historyContext, notThinkContent, userMessage);
        }
        
        System.out.println("augmentedPrompt is :" + prompt);
        return prompt;
    }

    private void saveMessages(String sessionId, String userMessage, String aiResponse) {
        try {
            conversationService.addMessage(sessionId, new Message("user", userMessage));
            if (aiResponse != null && !aiResponse.isEmpty()) {
                conversationService.addMessage(sessionId, new Message("assistant", aiResponse));
            }
        } catch (Exception e) {
            log.error("Failed to save messages", e);
        }
    }

}