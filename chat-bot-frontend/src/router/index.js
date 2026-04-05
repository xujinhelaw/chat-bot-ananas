import { createRouter, createWebHistory } from "vue-router";
import ChatView from "@/views/ChatView.vue";
import RagManage from "@/views/RagManage.vue";
import ConversationList from "@/views/ConversationList.vue";

const routes = [
  {
    path: "/",
    name: "home",
    component: ChatView,
  },
  {
    path: "/rag-manage",
    name: "RagManage",
    component: RagManage,
  },
  {
    path: "/conversations",
    name: "ConversationList",
    component: ConversationList,
  },
];

const router = createRouter({
  history: createWebHistory(process.env.BASE_URL),
  routes,
});

export default router;
