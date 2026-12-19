Chat Completions
curl https://api.arliai.com/v1/chat/completions -H "Content-Type: application/json" -H "Authorization: Bearer ARLIAI_API_KEY" -d '{
"model": "Mistral-Nemo-12B-Instruct-2407",
"messages": [
  {"role": "system", "content": "You are a helpful assistant."},
  {"role": "user", "content": "Hello!"},
  {"role": "assistant", "content": "Hi!, how can I help you today?"},
  {"role": "user", "content": "Say hello!"}
],
"repetition_penalty": 1.1,
"temperature": 0.7,
"top_p": 0.9,
"top_k": 40,
"max_tokens": 1024,
"stream": false
}'
NOTE: Some models might not accept system prompts.


Completions
curl https://api.arliai.com/v1/completions -H "Content-Type: application/json" -H "Authorization: Bearer ARLIAI_API_KEY" -d '{
"model": "Mistral-Nemo-12B-Instruct-2407",
"prompt": "<|begin_of_text|><|start_header_id|>system<|end_header_id|>\n\nYou are an assistant AI.<|eot_id|><|start_header_id|>user<|end_header_id|>\n\nHello there!<|eot_id|><|start_header_id|>assistant<|end_header_id|>\n\n",
"repetition_penalty": 1.1,
"temperature": 0.7,
"top_p": 0.9,
"top_k": 40,
"max_tokens": 1024,
"stream": false
}'
NOTE: Make sure to use the suggested prompt format for each model when using completions. Example shown is Llama 3 Instruct format.