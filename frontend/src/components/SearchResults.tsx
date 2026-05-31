'use client';

import { NodeMatch } from '@/types';

interface SearchResultsProps {
  matches: NodeMatch[];
  query: string;
  onNodeClick: (nodeId: string) => void;
  highlightedNodeId?: string | null;
}

export default function SearchResults({ matches, query, onNodeClick, highlightedNodeId }: SearchResultsProps) {
  if (!matches || matches.length === 0) {
    return null;
  }

  const getScoreColor = (score: number) => {
    if (score >= 0.8) return 'text-green-400';
    if (score >= 0.6) return 'text-yellow-400';
    if (score >= 0.4) return 'text-orange-400';
    return 'text-slate-500';
  };

  const getTypeBadge = (type?: string) => {
    const styles: Record<string, string> = {
      CLASS: 'bg-brand-500/20 text-brand-300 border-brand-500/30',
      METHOD: 'bg-purple-500/20 text-purple-300 border-purple-500/30',
      INTERFACE: 'bg-cyan-500/20 text-cyan-300 border-cyan-500/30',
      ENUM: 'bg-amber-500/20 text-amber-300 border-amber-500/30',
      RECORD: 'bg-pink-500/20 text-pink-300 border-pink-500/30',
      CONSTRUCTOR: 'bg-blue-500/20 text-blue-300 border-blue-500/30',
    };
    const style = styles[type || ''] || 'bg-slate-500/20 text-slate-300 border-slate-500/30';
    return <span className={`px-1.5 py-0.5 text-[9px] font-medium rounded border ${style}`}>{type || 'NODE'}</span>;
  };

  const highlightText = (text: string, highlight: string) => {
    if (!highlight.trim()) return text;
    const regex = new RegExp(`(${highlight.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')})`, 'gi');
    const parts = text.split(regex);
    return parts.map((part, i) =>
      regex.test(part) ? (
        <mark key={i} className="bg-yellow-500/30 text-yellow-200 px-0.5 rounded">
          {part}
        </mark>
      ) : (
        part
      )
    );
  };

  const parseMatchReason = (reason: string) => {
    const reasonMap: Record<string, string> = {
      'keyword_match': '关键词',
      'semantic_match': '语义',
      '关键词强匹配': '关键词强',
      '关键词匹配': '关键词',
      '语义高度相关': '语义强',
      '语义相关': '语义',
      '核心节点': '核心',
      '关键类型': '类型',
      '关联节点匹配': '关联',
      '综合匹配': '综合',
    };
    return reason.split(/[、,]/).map(r => {
      const trimmed = r.trim();
      return reasonMap[trimmed] || trimmed;
    }).join(' · ');
  };

  return (
    <div className="w-72 border-r border-[#2d2d44] bg-[#0f0f1e] flex flex-col shrink-0">
      <div className="px-4 py-3 border-b border-[#2d2d44]">
        <h2 className="text-sm font-medium text-white flex items-center gap-2">
          <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
            <path d="M22 11.08V12a10 10 0 1 1-5.93-9.14" />
            <path d="m9 11 3 3L22 4" />
          </svg>
          搜索结果
          <span className="ml-auto text-xs text-slate-500 font-normal">{matches.length} 条</span>
        </h2>
      </div>

      <div className="flex-1 overflow-y-auto">
        {matches.map((match, index) => {
          const node = match.node;
          const isHighlighted = highlightedNodeId === node.id;

          return (
            <div
              key={node.id || index}
              onClick={() => onNodeClick(node.id)}
              className={`px-3 py-2.5 border-b border-[#2d2d44]/50 cursor-pointer transition-all ${
                isHighlighted
                  ? 'bg-brand-500/15 border-l-2 border-l-brand-500'
                  : 'hover:bg-white/5 border-l-2 border-l-transparent'
              }`}
            >
              <div className="flex items-start gap-2">
                <span className={`text-sm font-mono font-semibold ${getScoreColor(match.score)} mt-0.5 w-10 shrink-0`}>
                  {(match.score * 100).toFixed(0)}%
                </span>
                <div className="flex-1 min-w-0">
                  <div className="flex items-center gap-1.5 mb-1">
                    {getTypeBadge(node.type)}
                    <span className="text-xs font-medium text-white truncate">
                      {highlightText(node.name || '', query)}
                    </span>
                  </div>
                  {node.qualifiedName && (
                    <p className="text-[10px] text-slate-500 truncate font-mono mb-1">
                      {node.qualifiedName}
                    </p>
                  )}
                  <div className="flex items-center gap-1.5 text-[10px] text-slate-400">
                    <span className="text-slate-500">原因:</span>
                    <span className="text-slate-400">{parseMatchReason(match.matchReason)}</span>
                  </div>
                </div>
              </div>
            </div>
          );
        })}
      </div>

      <div className="px-4 py-2 border-t border-[#2d2d44] bg-[#1a1a2e]/50">
        <div className="flex items-center justify-between text-[10px] text-slate-500">
          <span>混合检索策略已启用</span>
          <span className="font-mono">Hybrid + Rerank</span>
        </div>
      </div>
    </div>
  );
}
