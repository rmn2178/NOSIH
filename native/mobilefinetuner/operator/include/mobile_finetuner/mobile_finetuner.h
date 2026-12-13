/**
 * @file mobile_finetuner.h
 * @brief Stable C++17 public umbrella header for the MobileFineTuner operator
 *        core (consumed by NOSIH :mft-sdk on Android ARM64 / iQOO 16 SM8975
 *        and x86_64 host verification targets).
 *
 * Re-exports core tensors, mixed-precision dtypes, autograd/SIMD operators,
 * Q8_0 quantized LoRA linear layers, AutoModel/AutoTrainer, tokenizers, and
 * PowerMonitor thermal/battery throttling without exposing internal detail headers.
 */
#pragma once

#include "finetune_ops/core/dtype.h"
#include "finetune_ops/core/lm_loss.h"
#include "finetune_ops/core/memory_efficient_attention.h"
#include "finetune_ops/core/ops.h"
#include "finetune_ops/core/tensor.h"
#include "finetune_ops/core/tokenizer.h"

#include "finetune_ops/data/mmlu_dataset.h"
#include "finetune_ops/data/wikitext2_dataset.h"

#include "finetune_ops/graph/auto_model.h"
#include "finetune_ops/graph/gemma_lora_injector.h"
#include "finetune_ops/graph/gemma_model.h"
#include "finetune_ops/graph/gpt2_model.h"
#include "finetune_ops/graph/lora_injector.h"
#include "finetune_ops/graph/lora_saver.h"
#include "finetune_ops/graph/model_registry.h"
#include "finetune_ops/graph/qwen_model.h"
#include "finetune_ops/graph/safetensors_loader.h"

#include "finetune_ops/nn/lora_linear.h"

#include "finetune_ops/optim/adam.h"
#include "finetune_ops/optim/auto_trainer.h"
#include "finetune_ops/optim/gemma_trainer.h"
#include "finetune_ops/optim/optimizer.h"
#include "finetune_ops/optim/trainer.h"

#include "finetune_ops/energy/power_monitor.h"
