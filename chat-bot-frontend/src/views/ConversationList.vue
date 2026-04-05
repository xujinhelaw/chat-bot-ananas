<template>
  <div class="conversation-list">
    <div class="header">
      <h2>会话管理</h2>
      <button class="new-btn" @click="createConversation">新建会话</button>
    </div>
    <div class="list">
      <div
        v-for="conv in conversations"
        :key="conv.sessionId"
        class="conversation-item"
        :class="{ active: currentSessionId === conv.sessionId }"
        @click="selectConversation(conv)"
      >
        <div class="conv-info">
          <span class="conv-title">{{ conv.title || "新会话" }}</span>
          <span class="conv-time">{{ formatTime(conv.updateTime) }}</span>
        </div>
        <button
          class="delete-btn"
          @click.stop="deleteConversation(conv.sessionId)"
        >
          ×
        </button>
      </div>
    </div>
  </div>
</template>

<script>
export default {
  name: "ConversationList",
  data() {
    return {
      conversations: [],
      currentSessionId: null,
    };
  },
  methods: {
    async loadConversations() {
      try {
        const res = await fetch("http://localhost:8080/api/conversations");
        this.conversations = await res.json();
      } catch (err) {
        console.error("Failed to load conversations", err);
      }
    },
    async createConversation() {
      try {
        const res = await fetch("http://localhost:8080/api/conversations", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ title: "新会话" }),
        });
        const newConv = await res.json();
        this.$router.push({
          path: "/",
          query: { sessionId: newConv.sessionId },
        });
        this.loadConversations();
      } catch (err) {
        console.error("Failed to create conversation", err);
      }
    },
    selectConversation(conv) {
      this.currentSessionId = conv.sessionId;
      this.$router.push({ path: "/", query: { sessionId: conv.sessionId } });
    },
    async deleteConversation(sessionId) {
      if (!confirm("确定删除这个会话吗？")) return;
      try {
        await fetch(`http://localhost:8080/api/conversations/${sessionId}`, {
          method: "DELETE",
        });
        if (this.currentSessionId === sessionId) {
          this.$router.push({ path: "/" });
        }
        this.loadConversations();
      } catch (err) {
        console.error("Failed to delete conversation", err);
      }
    },
    formatTime(time) {
      if (!time) return "";
      const date = new Date(time);
      return (
        date.toLocaleDateString() +
        " " +
        date.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })
      );
    },
  },
  mounted() {
    this.loadConversations();
    this.currentSessionId = this.$route.query.sessionId;
  },
  watch: {
    "$route.query.sessionId"(newId) {
      this.currentSessionId = newId;
    },
  },
};
</script>

<style scoped>
.conversation-list {
  max-width: 600px;
  margin: 0 auto;
  padding: 20px;
}
.header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
}
.header h2 {
  margin: 0;
}
.new-btn {
  padding: 8px 16px;
  background-color: #28a745;
  color: white;
  border: none;
  border-radius: 6px;
  cursor: pointer;
}
.new-btn:hover {
  background-color: #218838;
}
.list {
  border: 1px solid #ddd;
  border-radius: 8px;
  overflow: hidden;
}
.conversation-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 12px 16px;
  border-bottom: 1px solid #eee;
  cursor: pointer;
  transition: background-color 0.2s;
}
.conversation-item:hover {
  background-color: #f5f5f5;
}
.conversation-item.active {
  background-color: #e3f2fd;
}
.conv-info {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.conv-title {
  font-weight: 500;
}
.conv-time {
  font-size: 12px;
  color: #999;
}
.delete-btn {
  background: none;
  border: none;
  font-size: 20px;
  color: #999;
  cursor: pointer;
  padding: 4px 8px;
}
.delete-btn:hover {
  color: #f44336;
}
</style>
