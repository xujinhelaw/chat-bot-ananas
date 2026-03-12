export OMP_NUM_THREADS=4
VLLM_ATTENTION_BACKEND=FLASHINFER \
vllm serve Qwen/Qwen3-Coder-30B-A3B-Instruct-FP8 \
--served-model-name qwen3-coder-flash \
--max-model-len 200000 \
--gpu-memory-utilization 0.85 \
--kv-cache-dtype fp8_e4m3 \
--port 6006