# 1、下载源码  
```
git clone https://github.com/xujinhelaw/chat-bot-ananas.git
```  
# 2、使用Idea软件打开项目chat-bot-ananas  
项目结构如下  
```
chat-bot-ananas/ (根项目)
└── llm-server-vibe-coding/ (用于AI辅助编程[vibe coding]的大模型服务端模块)
│   ├── api-vllm.sh（大模型启动和开放接口代码）
│   ├── download-vllm.py（大模型下载代码）
│   ├── environment-vllm.sh（大模型部署和访问客户端需要的依赖包）
│   ├── environment-vllm.yml（TODO:大模型部署和访问客户端需要的依赖包）
└──settings.xml（maven仓配置文件）
```    
# 3、Vibe Coding大模型启动和插件配置  
## 3.1 安装依赖  
```
environment-vllm.sh
```
## 3.2 下载大模型
```
python download-qwencoder.py
```
## 3.3 启动大模型
```
sh api-vllm.py
```  
## 3.4 在各个AI辅助编码插件中配置访问地址  
下面以continue插件为例：  
在IDE的插件市场中找到continue，并进行安装，安装后配置config.yaml  
文件所在位置file/home/user/.continue/config.yaml
```
name: Local Config
version: 1.0.0
schema: v1
full_roles: &full_roles
  roles:
    - chat
    - autocomplete
    - edit
    - apply
models:
  - name: qwen3-coder-flash
    provider: vllm
    model: qwen3-coder-flash
    apiBase: http://localhost:6006/v1
    <<: *full_roles
    defaultCompletionOptions:
      contextLength: 65536
      temperature: 0.5
    autocompleteOptions:
      onlyMyCode: true
      debounceDelay: 400
      maxPromptTokens: 4096
      template:
        <|im_start|>system
        You are a code completion assistant.<|im_end|>
        <|im_start|>user
        <|fim_prefix|>{{{prefix}}}<|fim_suffix|>{{{suffix}}}<|fim_middle|><|im_end|>
        <|im_start|>assistant
```




