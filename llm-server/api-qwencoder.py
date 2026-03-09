#fastapi 用于开放大模型访问接口
from fastapi import FastAPI, Request
#StreamingResponse 用于开放大模型访问接口流式响应
from fastapi.responses import StreamingResponse
#threading  用于多线程处理大模型接口访问
from threading import Thread
#在没有大并发的情况下，asyncio 异步io用于模拟延迟
import asyncio
#transformers ，大名鼎鼎的大模型注意力机制框架实现库
from transformers import AutoTokenizer, AutoModelForCausalLM, GenerationConfig, TextIteratorStreamer
#一个基于asyncio开发的一个轻量级高效的web服务器框架
import uvicorn
import json
#统计执行时间
import datetime
# torch 开源机器学习库，主要用于张量计算和梯度计算
import torch
#解决跨域问题
from fastapi.middleware.cors import CORSMiddleware
#判断指定的路径下是否有数据
import os
#用于给模型叠加lora参数
from peft import PeftModel
#用于启动embedding大模型
from pydantic import BaseModel
from typing import List, Dict, Any
from sentence_transformers import SentenceTransformer

## 大模型啟動配置
USE_LORA = False      # 控制是否加载 LoRA
USE_Embedding = False      # 控制是否启用 Embedding模型
os.environ['OMP_NUM_THREADS'] = '16'
os.environ["TOKENIZERS_PARALLELISM"] = "false"
# 或者设为 "true" 试试，但通常设为 false 避免 fork 死锁更稳妥

# 设置设备参数
# 自动检测设备：优先使用CUDA，否则使用CPU
if torch.cuda.is_available():
    DEVICE = "cuda"
    DEVICE_ID = "0"  # 可根据需要修改为其他GPU设备ID
    CUDA_DEVICE = "auto"
    TORCH_DTYPE = torch.float16
    print("使用GPU")
else:
    DEVICE = "cpu"
    DEVICE_ID = ""
    CUDA_DEVICE = "cpu"
    TORCH_DTYPE = torch.float32
    print("使用CPU")

# 清理GPU内存函数
def torch_gc():
    if torch.cuda.is_available():  # 检查是否可用CUDA
        with torch.cuda.device(CUDA_DEVICE):  # 为训练工具指定CUDA设备
            torch.cuda.empty_cache()  # 清空CUDA缓存
            torch.cuda.ipc_collect()  # 收集CUDA内存碎片

# 创建FastAPI应用
app = FastAPI()

# 添加 CORS 中间件
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],  # 或指定具体域名，如 ["http://localhost:6006"]
    allow_credentials=True,
    allow_methods=["*"],  # 允许所有方法（GET, POST, OPTIONS 等）
    allow_headers=["*"],  # 允许所有头
)

# --- 1. 定义流式生成函数 ---
def generate_stream(json_post_list: str, max_new_tokens: int = 512):
    global model, tokenizer  # 声明全局变量以便在函数内部使用模型和分词器
    messages = json_post_list.get('messages')
    tools = json_post_list.get("tools")
    print(f"生成流式响应的异步生成器,tools is {repr(tools)}")
    stream = json_post_list.get("stream")
    temperature = json_post_list.get("temperature")

    input_ids = tokenizer.apply_chat_template(
        messages,  # 要格式化的消息
        tools=tools,
        tool_choice="auto",  # 强制调用mcp工具
        tokenize=False, # 不进行分词
        add_generation_prompt=True, # 添加生成提示
        enable_thinking=True # 是否开启思考模式，默认开启
    )

    # 对输入进行编码
    model_inputs = tokenizer(
        [input_ids],
        return_tensors="pt",
        add_special_tokens=True,
        padding=True # 确保有padding逻辑，返回便会有attention_mask，避免模型处理大量的无效Padding数据
    ).to(model.device)

    if stream:
        # 创建TextIteratorStreamer，用于流式获取生成的token
        streamer = TextIteratorStreamer(tokenizer, skip_prompt=True, timeout=10.0)
        print(f"TextIteratorStreamer 执行结束！")
    else:
        streamer = None  # 不启用流式

    # 执行大模型计算输出
    # 提取 input_ids 和 attention_mask
    input_ids = model_inputs.input_ids
    attention_mask = model_inputs.attention_mask
    model.generate(
    input_ids=input_ids,
    attention_mask=attention_mask,  # 将 attention_mask 传给 generate！
    max_new_tokens=max_new_tokens,
    temperature=temperature,
    streamer=streamer,
    pad_token_id=tokenizer.eos_token_id # 显式指定 pad_token_id，防止警告
    )

    # 对输出进行流式响应
    async def stream_response():
        is_end_of = False
        is_start_tool = False
        is_end_tool = False
        tool_call_content = ""
        for text in streamer:
            if text:
                # 处理消息分割符，<|im_start|>表示一条消息的开始，
                #<|im_end|> 表示一条消息的结束，<|endoftext|>表示文本生成结束
                if text.find("<|im_start|>")!= -1:
                    text = text.replace("<|im_start|>", "")
                if text.find("<|im_end|>")!= -1:
                    text = text.replace("<|im_end|>", "")
                if text.find("assistant")!= -1:
                    text = text.replace("assistant", "")
                if text.find("user")!= -1:
                    text = text.replace("user", "")
                if text.find("<|endoftext|>")!=-1:
                    text = text.replace("<|endoftext|>", "").strip()
                    is_end_of = True
                if text.find("<tool_call>")!=-1:
                    text = text.replace("<tool_call>", "").strip()
                    is_start_tool = True
                    print(f"is_start_tool is:{is_start_tool}")
                if text.find("</tool_call>")!=-1:
                    is_end_tool = True
                    print(f"is_end_tool is:{is_end_tool}")

                chunk = {
                    "id": f"chatcmpl-{datetime.datetime.now().timestamp()}",
                    "object": "chat.completion.chunk",
                    "created": int(datetime.datetime.now().timestamp()),
                    "model": "qwen",
                    "choices": [
                        {
                            "index": 0,
                            "delta": {},
                            "finish_reason": None
                        }
                    ]
                }

                if is_end_tool:
                    tool_data = json.loads(tool_call_content.strip())
                    name = tool_data.get("name")
                    arguments = tool_data.get("arguments", {})
                    arguments = json.dumps(arguments, ensure_ascii=False)
                    tool_call_id = None
                    tool_call = {
                        "type": "function",
                        "function": {
                            "name": name,
                            "arguments": arguments
                        },
                        "id": tool_call_id or f"call_{hash(tool_call_content) % 1000000:06d}"
                    }

                    chunk["choices"][0]["delta"]["tool_calls"] = tool_call
                    is_start_tool = False
                    is_end_tool = False
                    tool_call_content = ""
                if is_start_tool:
                    tool_call_content = tool_call_content + text
                    print(f"tool_call_content is:{repr(tool_call_content)}")
                    continue
                else:
                    chunk["choices"][0]["delta"]["content"] = text

                # 用yield迭代推送对话内容
                yield f"data: {json.dumps(chunk)}\n\n"
                #await asyncio.sleep(0.1) #模拟延迟
                print(f"return data is: {json.dumps(chunk)}")
                print(f"content is:{repr(text)}")

                if is_end_of :#处理完结束符<|endoftext|>需要跳出循环
                    break
            else:
                print(f"text is null.original text is:[{repr(text)}]")
        # 发送结束 chunk
        final_chunk = {
            "id": f"chatcmpl-{datetime.datetime.now().timestamp()}",
            "object": "chat.completion.chunk",
            "created": int(datetime.datetime.now().timestamp()),
            "model": "qwen",
            "choices": [
                {
                    "index": 0,
                    "delta": {},
                    "finish_reason": "stop"
                }
            ]
        }
        yield f"data: {json.dumps(final_chunk)}\n\n"
        yield "data: [DONE]\n\n"
        print(f"响应结束！！！")
    # StreamingResponse下的返回信息
    return StreamingResponse(
        stream_response(),
        media_type="text/event-stream"
    )

@app.post("/v1/chat/completions")
async def stream_chat(request: Request):
    """
    流式聊天API端点。
    客户端发送JSON: {"prompt": "你的问题", "max_tokens": 512}
    服务器返回text/event-stream流。
    """
    json_post_raw = await request.json()  # 获取POST请求的JSON数据
    print(f"生成流式响应的异步生成器,request_raw is {json_post_raw}")
    json_post = json.dumps(json_post_raw)  # 将JSON数据转换为字符串
    json_post_list = json.loads(json_post)  # 将字符串转换为Python对象
    return generate_stream(json_post_list,512)

# ================== Embedding大模型 请求/响应模型定义 ==================

class EmbeddingRequest(BaseModel):
    input: List[str]  # Spring AI 发送的是 input 字段
    model: str = None  # 可选


class UsageInfo(BaseModel):
    prompt_tokens: int = 0
    total_tokens: int = 0


class DataItem(BaseModel):
    embedding: List[float]
    index: int
    object: str = "embedding"


class OpenAIEmbeddingResponse(BaseModel):
    data: List[DataItem]
    model: str = "bge-large-zh-v1.5"
    usage: UsageInfo
    object: str = "list"

# ================== Embedding大模型 API ==================
@app.post("/v1/embeddings", response_model=OpenAIEmbeddingResponse)
async def create_embeddings(request: EmbeddingRequest):
    texts = request.input

    if not texts or len(texts) == 0:
        raise HTTPException(status_code=400, detail="输入文本不能为空")

    try:
        # 生成嵌入向量
        embeddings = embedding_model.encode(
            sentences=texts,
            batch_size=32,
            convert_to_numpy=True,
            normalize_embeddings=True  # BGE 推荐归一化
        )

        # 构造响应数据
        data_items = [
            DataItem(embedding=emb.tolist(), index=i)
            for i, emb in enumerate(embeddings)
        ]

        # 简单统计 token 数（BGE 不分词，按空格粗略估算）
        prompt_tokens = sum(len(text.split()) for text in texts)
        usage = UsageInfo(prompt_tokens=prompt_tokens, total_tokens=prompt_tokens)

        return OpenAIEmbeddingResponse(data=data_items, usage=usage)

    except Exception as e:
        logger.error(f"嵌入向量生成失败: {e}")
        raise HTTPException(status_code=500, detail=str(e))

# 主函数入口
if __name__ == '__main__':
    # 加载预训练的分词器和模型
    print("正在加载模型... ...")
    model_path = "./Qwen/Qwen3-Coder-30B-A3B-Instruct-FP8"
    tokenizer = AutoTokenizer.from_pretrained(model_path, trust_remote_code=True)
    # 可以通过自定义device_map将模型的不同分层分配到不同的GPU达到GPU的高效使用
    model = AutoModelForCausalLM.from_pretrained(model_path,torch_dtype=TORCH_DTYPE, device_map=CUDA_DEVICE, trust_remote_code=True).eval()
    model.generation_config = GenerationConfig.from_pretrained(model_path, trust_remote_code=True) # 可指定
    model.eval()  # 设置模型为评估模式
    # 加载LoRA 权重
    lora_path="./llm-finetune/lora-alpaca-qwen2-finetuned"
    if USE_LORA and os.path.exists(lora_path):
        print("正在加载LoRA权重... ...")
        start_time = datetime.datetime.now()
        print(f"LoRA权重路径为：{lora_path}")
        model = PeftModel.from_pretrained(model, lora_path)
        end_time = datetime.datetime.now()
        cos_time = (end_time - start_time).seconds
        print(f"LoRA权重加载完成。耗时：{cos_time} 秒。")
    # 加载embedding大模型
    embedding_model_path = "./BAAI/bge-large-zh-v1.5"
    embedding_model_name = "BAAI/bge-large-zh-v1.5"
    if USE_Embedding and os.path.exists(embedding_model_path):
        print("正在加载embedding大模型... ...")
        start_time = datetime.datetime.now()
        print(f"embedding大模型路径为：{embedding_model_path}")
        embedding_model = SentenceTransformer(embedding_model_name, device=DEVICE)
        end_time = datetime.datetime.now()
        cos_time = (end_time - start_time).seconds
        print(f"embedding大模型加载完成。耗时：{cos_time} 秒。")
    print("模型加载完成。")
    # 启动FastAPI应用
    uvicorn.run(app, host='0.0.0.0', port=6006)  # 在指定端口和主机上启动应用