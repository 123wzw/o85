'use client';

import { useState, useEffect } from 'react';
import { EmbeddingModelInfo } from '@/types';

interface ModelManagerDialogProps {
  onClose: () => void;
}

export default function ModelManagerDialog({ onClose }: ModelManagerDialogProps) {
  const [models, setModels] = useState<EmbeddingModelInfo[]>([]);
  const [loading, setLoading] = useState(true);
  const [showAddForm, setShowAddForm] = useState(false);
  const [newModel, setNewModel] = useState({
    modelId: '',
    modelName: '',
    modelPath: '',
    dimension: 768,
    description: '',
  });

  useEffect(() => {
    fetchModels();
  }, []);

  const fetchModels = async () => {
    try {
      const res = await fetch('/api/models');
      const data = await res.json();
      setModels(data);
    } catch (e) {
      console.error('Failed to fetch models:', e);
    } finally {
      setLoading(false);
    }
  };

  const handleSwitchModel = async (modelId: string) => {
    try {
      const res = await fetch(`/api/models/${modelId}/switch`, {
        method: 'POST',
      });
      if (res.ok) {
        await fetchModels();
      }
    } catch (e) {
      console.error('Failed to switch model:', e);
    }
  };

  const handleRebuildIndex = async (modelId: string) => {
    try {
      await fetch(`/api/models/${modelId}/index/rebuild`, {
        method: 'POST',
      });
      alert('索引重建任务已启动，将在后台执行');
    } catch (e) {
      console.error('Failed to rebuild index:', e);
    }
  };

  const handleHotSwap = async (modelId: string) => {
    try {
      const res = await fetch(`/api/models/${modelId}/index/hot-swap`, {
        method: 'POST',
      });
      const data = await res.json();
      alert(data.message || '热切换索引任务已启动');
    } catch (e) {
      console.error('Failed to hot swap index:', e);
    }
  };

  const handleAddModel = async () => {
    if (!newModel.modelId || !newModel.modelPath) {
      alert('请填写模型ID和路径');
      return;
    }
    try {
      const res = await fetch('/api/models', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(newModel),
      });
      if (res.ok) {
        await fetchModels();
        setShowAddForm(false);
        setNewModel({
          modelId: '',
          modelName: '',
          modelPath: '',
          dimension: 768,
          description: '',
        });
      }
    } catch (e) {
      console.error('Failed to add model:', e);
    }
  };

  const handleDeleteModel = async (modelId: string) => {
    if (!confirm(`确定要删除模型 ${modelId} 吗？`)) return;
    try {
      const res = await fetch(`/api/models/${modelId}`, {
        method: 'DELETE',
      });
      if (res.ok) {
        await fetchModels();
      }
    } catch (e) {
      console.error('Failed to delete model:', e);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 backdrop-blur-sm">
      <div className="w-[600px] max-h-[85vh] bg-[#1a1a2e] border border-[#2d2d44] rounded-xl shadow-2xl overflow-hidden flex flex-col">
        <div className="px-5 py-4 border-b border-[#2d2d44] flex items-center justify-between">
          <h3 className="text-sm font-semibold text-white flex items-center gap-2">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" className="text-purple-400">
              <path d="M12 2L2 7l10 5 10-5-10-5z" />
              <path d="M2 17l10 5 10-5" />
              <path d="M2 12l10 5 10-5" />
            </svg>
            Embedding 模型管理
          </h3>
          <button
            onClick={onClose}
            className="text-slate-500 hover:text-white transition-colors"
          >
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
              <path d="M18 6 6 18M6 6l12 12" />
            </svg>
          </button>
        </div>

        <div className="p-5 space-y-4 overflow-y-auto flex-1">
          <div className="flex items-center justify-between">
            <span className="text-xs text-slate-400">已加载模型 ({models.length})</span>
            <button
              onClick={() => setShowAddForm(!showAddForm)}
              className="flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium text-white bg-purple-500 hover:bg-purple-600 rounded-lg transition-colors"
            >
              <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="3">
                <path d="M12 5v14M5 12h14" />
              </svg>
              添加私有模型
            </button>
          </div>

          {showAddForm && (
            <div className="p-4 rounded-lg bg-purple-500/10 border border-purple-500/30 space-y-3">
              <div className="flex items-center justify-between">
                <span className="text-xs font-medium text-purple-300">注册新模型</span>
                <button
                  onClick={() => setShowAddForm(false)}
                  className="text-xs text-slate-400 hover:text-white"
                >
                  取消
                </button>
              </div>
              <div className="grid grid-cols-2 gap-3">
                <input
                  type="text"
                  placeholder="模型ID (如: my-embedding-v1)"
                  value={newModel.modelId}
                  onChange={e => setNewModel(prev => ({ ...prev, modelId: e.target.value }))}
                  className="col-span-1 bg-[#0a0a1a] border border-[#2d2d44] rounded-lg px-3 py-2 text-xs text-slate-200 placeholder-slate-600 outline-none focus:border-purple-500"
                />
                <input
                  type="text"
                  placeholder="显示名称"
                  value={newModel.modelName}
                  onChange={e => setNewModel(prev => ({ ...prev, modelName: e.target.value }))}
                  className="col-span-1 bg-[#0a0a1a] border border-[#2d2d44] rounded-lg px-3 py-2 text-xs text-slate-200 placeholder-slate-600 outline-none focus:border-purple-500"
                />
              </div>
              <input
                type="text"
                placeholder="模型路径 (本地路径或 HuggingFace ID)"
                value={newModel.modelPath}
                onChange={e => setNewModel(prev => ({ ...prev, modelPath: e.target.value }))}
                className="w-full bg-[#0a0a1a] border border-[#2d2d44] rounded-lg px-3 py-2 text-xs text-slate-200 placeholder-slate-600 outline-none focus:border-purple-500"
              />
              <div className="grid grid-cols-2 gap-3">
                <input
                  type="number"
                  placeholder="向量维度"
                  value={newModel.dimension}
                  onChange={e => setNewModel(prev => ({ ...prev, dimension: parseInt(e.target.value) || 768 }))}
                  className="col-span-1 bg-[#0a0a1a] border border-[#2d2d44] rounded-lg px-3 py-2 text-xs text-slate-200 placeholder-slate-600 outline-none focus:border-purple-500"
                />
                <input
                  type="text"
                  placeholder="描述"
                  value={newModel.description}
                  onChange={e => setNewModel(prev => ({ ...prev, description: e.target.value }))}
                  className="col-span-1 bg-[#0a0a1a] border border-[#2d2d44] rounded-lg px-3 py-2 text-xs text-slate-200 placeholder-slate-600 outline-none focus:border-purple-500"
                />
              </div>
              <button
                onClick={handleAddModel}
                className="w-full py-2 text-xs font-medium text-white bg-purple-500 hover:bg-purple-600 rounded-lg transition-colors"
              >
                注册并加载模型
              </button>
            </div>
          )}

          {loading ? (
            <div className="py-12 text-center text-xs text-slate-500">
              加载中...
            </div>
          ) : (
            <div className="space-y-2">
              {models.map(model => (
                <div
                  key={model.modelId}
                  className={`p-4 rounded-lg border transition-all ${
                    model.isActive
                      ? 'bg-purple-500/10 border-purple-500/50'
                      : 'bg-[#0a0a1a] border-[#2d2d44] hover:border-purple-500/30'
                  }`}
                >
                  <div className="flex items-start justify-between">
                    <div className="flex items-center gap-3">
                      <div className={`w-10 h-10 rounded-lg flex items-center justify-center ${
                        model.isActive
                          ? 'bg-purple-500/30'
                          : 'bg-[#1a1a2e]'
                      }`}>
                        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" className={model.isActive ? 'text-purple-400' : 'text-slate-500'}>
                          <path d="M12 2L2 7l10 5 10-5-10-5z" />
                          <path d="M2 17l10 5 10-5" />
                          <path d="M2 12l10 5 10-5" />
                        </svg>
                      </div>
                      <div>
                        <div className="flex items-center gap-2">
                          <span className="text-sm font-medium text-white">
                            {model.modelName || model.modelId}
                          </span>
                          {model.isActive && (
                            <span className="px-2 py-0.5 text-[9px] font-medium text-purple-300 bg-purple-500/20 rounded-full border border-purple-500/30">
                              当前使用
                            </span>
                          )}
                          {model.isPrivate && (
                            <span className="px-2 py-0.5 text-[9px] font-medium text-orange-300 bg-orange-500/20 rounded-full border border-orange-500/30">
                              私有
                            </span>
                          )}
                        </div>
                        <p className="text-[10px] text-slate-500 font-mono mt-0.5">
                          {model.modelId} · {model.dimension} 维
                        </p>
                        {model.description && (
                          <p className="text-[11px] text-slate-400 mt-1">{model.description}</p>
                        )}
                      </div>
                    </div>
                  </div>

                  <div className="flex items-center gap-2 mt-3 pt-3 border-t border-[#2d2d44]/50">
                    {!model.isActive && (
                      <button
                        onClick={() => handleSwitchModel(model.modelId)}
                        className="flex-1 py-1.5 text-[11px] font-medium text-purple-300 bg-purple-500/10 hover:bg-purple-500/20 rounded-lg transition-colors"
                      >
                        切换到此模型
                      </button>
                    )}
                    <button
                      onClick={() => handleRebuildIndex(model.modelId)}
                      className="px-3 py-1.5 text-[11px] font-medium text-slate-300 bg-[#2d2d44] hover:bg-[#3d3d54] rounded-lg transition-colors"
                    >
                      重建索引
                    </button>
                    <button
                      onClick={() => handleHotSwap(model.modelId)}
                      className="px-3 py-1.5 text-[11px] font-medium text-green-300 bg-green-500/10 hover:bg-green-500/20 rounded-lg transition-colors"
                    >
                      热切换
                    </button>
                    {!model.isActive && model.modelId !== 'default' && (
                      <button
                        onClick={() => handleDeleteModel(model.modelId)}
                        className="px-3 py-1.5 text-[11px] font-medium text-red-300 bg-red-500/10 hover:bg-red-500/20 rounded-lg transition-colors"
                      >
                        删除
                      </button>
                    )}
                  </div>
                </div>
              ))}
            </div>
          )}

          <div className="p-4 rounded-lg bg-slate-500/10 border border-slate-500/20">
            <div className="text-[10px] uppercase tracking-wider text-slate-500 mb-2">关于热切换</div>
            <p className="text-[11px] text-slate-400">
              热切换模式会在后台构建新索引，构建完成后自动切换。
              切换过程中搜索服务不会中断，适合生产环境重建索引。
            </p>
          </div>
        </div>
      </div>
    </div>
  );
}
