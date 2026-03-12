import torch
#通过modelscope的包进行模型下载
from modelscope import snapshot_download, AutoModel, AutoTokenizer
from modelscope import GenerationConfig
# 第一个参数为模型名称，参数cache_dir为模型的下载路径，
#Qwen3-Coder-30B-A3B-Instruct-FP8大小30G，Qwen3-Coder-30B-A3B-Instruct大小60G
model_dir = snapshot_download('Qwen/Qwen3-Coder-30B-A3B-Instruct-FP8', cache_dir='./')
