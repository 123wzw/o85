'use client';

import { GraphNode } from '@/types';

interface CodePanelProps {
  node: GraphNode | null;
  onClose: () => void;
}

export default function CodePanel({ node, onClose }: CodePanelProps) {
  if (!node) return null;

  const typeColor: Record<string, string> = {
    CLASS: 'bg-brand-500/20 text-brand-300 border-brand-500/30',
    INTERFACE: 'bg-cyan-500/20 text-cyan-300 border-cyan-500/30',
    METHOD: 'bg-purple-500/20 text-purple-300 border-purple-500/30',
  };

  const badgeClass = typeColor[node.type || ''] || 'bg-slate-500/20 text-slate-300 border-slate-500/30';

  const formatCode = (code: string) => {
    const lines = code.split('\n');
    return lines.map((line, i) => (
      <div key={i} className="flex">
        <span className="w-10 shrink-0 text-right pr-3 text-slate-600 select-none text-xs leading-5">
          {i + 1}
        </span>
        <span className="text-slate-300 text-xs leading-5 whitespace-pre-wrap break-all">
          {line}
        </span>
      </div>
    ));
  };

  return (
    <div className="w-[420px] border-l border-[#2d2d44] bg-[#111827] flex flex-col shrink-0">
      <div className="flex items-center justify-between px-4 py-3 border-b border-[#2d2d44]">
        <div className="flex items-center gap-2">
          <span className={`px-2 py-0.5 text-[10px] font-medium rounded border ${badgeClass}`}>
            {node.type || 'NODE'}
          </span>
          <h3 className="text-sm font-medium text-white truncate max-w-[250px]">{node.name}</h3>
        </div>
        <button
          onClick={onClose}
          className="p-1 text-slate-500 hover:text-white transition-colors rounded hover:bg-white/5"
        >
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
            <path d="M18 6 6 18M6 6l12 12" />
          </svg>
        </button>
      </div>

      <div className="px-4 py-3 space-y-3 border-b border-[#2d2d44]">
        {node.qualifiedName && (
          <div>
            <span className="text-[10px] uppercase tracking-wider text-slate-500">全限定名</span>
            <p className="text-xs text-slate-300 mt-1 font-mono break-all">{node.qualifiedName}</p>
          </div>
        )}
        {node.filePath && (
          <div>
            <span className="text-[10px] uppercase tracking-wider text-slate-500">文件路径</span>
            <p className="text-xs text-slate-300 mt-1 font-mono break-all">{node.filePath}</p>
          </div>
        )}
        {node.startLine && node.endLine && (
          <div>
            <span className="text-[10px] uppercase tracking-wider text-slate-500">行范围</span>
            <p className="text-xs text-slate-300 mt-1">{node.startLine} - {node.endLine}</p>
          </div>
        )}
      </div>

      <div className="flex-1 overflow-auto">
        {node.sourceCode ? (
          <div className="px-2 py-2 bg-[#0a0a1a] min-h-full">
            <div className="flex items-center gap-2 px-2 mb-2">
              <div className="w-2.5 h-2.5 rounded-full bg-red-500/60" />
              <div className="w-2.5 h-2.5 rounded-full bg-yellow-500/60" />
              <div className="w-2.5 h-2.5 rounded-full bg-green-500/60" />
              <span className="text-[10px] text-slate-600 ml-2">源代码</span>
            </div>
            <div className="font-mono">
              {formatCode(node.sourceCode.substring(0, 5000))}
            </div>
          </div>
        ) : (
          <div className="flex items-center justify-center h-full text-slate-600 text-sm">
            暂无源代码
          </div>
        )}
      </div>
    </div>
  );
}
