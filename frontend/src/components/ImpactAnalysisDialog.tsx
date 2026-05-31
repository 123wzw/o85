'use client';

import { useState } from 'react';
import { ImpactAnalysisRequest, ImpactAnalysisResult } from '@/types';

interface ImpactAnalysisDialogProps {
  onAnalyze: (request: ImpactAnalysisRequest) => Promise<ImpactAnalysisResult>;
  onResult: (result: ImpactAnalysisResult) => void;
}

export default function ImpactAnalysisDialog({ onAnalyze, onResult }: ImpactAnalysisDialogProps) {
  const [open, setOpen] = useState(false);
  const [loading, setLoading] = useState(false);
  const [repoUrl, setRepoUrl] = useState('');
  const [prTitle, setPrTitle] = useState('');
  const [changedFiles, setChangedFiles] = useState('');

  const handleSubmit = async () => {
    const fileList = changedFiles
      .split('\n')
      .map(f => f.trim())
      .filter(f => f);

    if (fileList.length === 0) {
      alert('请输入变更文件列表');
      return;
    }

    setLoading(true);
    try {
      const result = await onAnalyze({
        repoUrl,
        prTitle,
        changedFiles: fileList,
      });
      onResult(result);
      setOpen(false);
      setChangedFiles('');
    } catch (e) {
      alert('分析失败，请检查后端服务');
    } finally {
      setLoading(false);
    }
  };

  const handleQuickDemo = () => {
    setChangedFiles('src/main/java/com/example/service/PaymentService.java\nsrc/main/java/com/example/controller/PaymentController.java');
    setPrTitle('feat: 优化支付流程');
  };

  if (!open) {
    return (
      <button
        onClick={() => setOpen(true)}
        className="flex items-center gap-2 px-3 py-1.5 text-xs font-medium text-orange-300 bg-orange-500/10 border border-orange-500/30 rounded-lg hover:bg-orange-500/20 transition-colors"
      >
        <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
          <circle cx="12" cy="12" r="10" />
          <path d="M12 16v-4" />
          <path d="M12 8h.01" />
        </svg>
        PR影响分析
      </button>
    );
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 backdrop-blur-sm">
      <div className="w-[500px] max-h-[80vh] bg-[#1a1a2e] border border-[#2d2d44] rounded-xl shadow-2xl overflow-hidden flex flex-col">
        <div className="px-5 py-4 border-b border-[#2d2d44] flex items-center justify-between">
          <h3 className="text-sm font-semibold text-white flex items-center gap-2">
            <span className="text-orange-400">⚠️</span>
            代码变更影响分析
          </h3>
          <button
            onClick={() => setOpen(false)}
            className="text-slate-500 hover:text-white transition-colors"
          >
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
              <path d="M18 6 6 18M6 6l12 12" />
            </svg>
          </button>
        </div>

        <div className="p-5 space-y-4 overflow-y-auto flex-1">
          <div>
            <label className="text-[11px] uppercase tracking-wider text-slate-500 mb-1.5 block">
              PR 标题
            </label>
            <input
              type="text"
              value={prTitle}
              onChange={e => setPrTitle(e.target.value)}
              placeholder="例如: feat: 优化支付流程"
              className="w-full bg-[#0a0a1a] border border-[#2d2d44] rounded-lg px-3 py-2 text-sm text-slate-200 placeholder-slate-600 outline-none focus:border-orange-500 transition-colors"
            />
          </div>

          <div>
            <label className="text-[11px] uppercase tracking-wider text-slate-500 mb-1.5 block">
              仓库地址 (可选)
            </label>
            <input
              type="text"
              value={repoUrl}
              onChange={e => setRepoUrl(e.target.value)}
              placeholder="https://github.com/your/repo.git"
              className="w-full bg-[#0a0a1a] border border-[#2d2d44] rounded-lg px-3 py-2 text-sm text-slate-200 placeholder-slate-600 outline-none focus:border-orange-500 transition-colors"
            />
          </div>

          <div>
            <div className="flex items-center justify-between mb-1.5">
              <label className="text-[11px] uppercase tracking-wider text-slate-500">
                变更文件列表
              </label>
              <button
                onClick={handleQuickDemo}
                className="text-[10px] text-brand-400 hover:text-brand-300 transition-colors"
              >
                填充示例
              </button>
            </div>
            <textarea
              value={changedFiles}
              onChange={e => setChangedFiles(e.target.value)}
              placeholder="每行一个文件路径，例如:&#10;src/main/java/com/example/service/PaymentService.java&#10;src/main/java/com/example/controller/PaymentController.java"
              rows={8}
              className="w-full bg-[#0a0a1a] border border-[#2d2d44] rounded-lg px-3 py-2 text-sm text-slate-200 placeholder-slate-600 outline-none focus:border-orange-500 transition-colors font-mono resize-none"
            />
          </div>

          <div className="p-3 rounded-lg bg-slate-500/10 border border-slate-500/20">
            <div className="text-[10px] text-slate-500 mb-1">分析说明</div>
            <ul className="text-[11px] text-slate-400 space-y-1">
              <li>• 自动追踪变更方法的下游调用链</li>
              <li>• 识别潜在风险点（支付、认证、数据层等）</li>
              <li>• 图谱红色高亮显示受影响节点</li>
              <li>• 提供测试建议和风险缓解措施</li>
            </ul>
          </div>
        </div>

        <div className="px-5 py-4 border-t border-[#2d2d44] flex gap-3 justify-end">
          <button
            onClick={() => setOpen(false)}
            className="px-4 py-2 text-xs font-medium text-slate-400 hover:text-white transition-colors"
          >
            取消
          </button>
          <button
            onClick={handleSubmit}
            disabled={loading}
            className="px-4 py-2 text-xs font-medium text-white bg-orange-500 hover:bg-orange-600 disabled:opacity-50 disabled:cursor-not-allowed rounded-lg transition-colors flex items-center gap-2"
          >
            {loading ? (
              <>
                <div className="w-3.5 h-3.5 border-2 border-white/30 border-t-white rounded-full animate-spin" />
                分析中...
              </>
            ) : (
              <>开始分析</>
            )}
          </button>
        </div>
      </div>
    </div>
  );
}
