'use client';

import { useState } from 'react';
import { RiskPoint, ImpactSummary } from '@/types';

interface ImpactAnalysisPanelProps {
  summary?: ImpactSummary;
  riskPoints?: RiskPoint[];
  onRiskPointClick?: (qualifiedName: string) => void;
  onClose?: () => void;
}

export default function ImpactAnalysisPanel({
  summary,
  riskPoints,
  onRiskPointClick,
  onClose,
}: ImpactAnalysisPanelProps) {
  const [expandedRisk, setExpandedRisk] = useState<string | null>(null);

  if (!summary && !riskPoints) {
    return null;
  }

  const getRiskColor = (level: string) => {
    switch (level) {
      case 'CRITICAL':
        return {
          bg: 'bg-red-500/20',
          border: 'border-red-500/50',
          text: 'text-red-400',
          dot: 'bg-red-500',
        };
      case 'HIGH':
        return {
          bg: 'bg-orange-500/20',
          border: 'border-orange-500/50',
          text: 'text-orange-400',
          dot: 'bg-orange-500',
        };
      case 'MEDIUM':
        return {
          bg: 'bg-yellow-500/20',
          border: 'border-yellow-500/50',
          text: 'text-yellow-400',
          dot: 'bg-yellow-500',
        };
      default:
        return {
          bg: 'bg-green-500/20',
          border: 'border-green-500/50',
          text: 'text-green-400',
          dot: 'bg-green-500',
        };
    }
  };

  const getRiskLevelName = (level: string) => {
    switch (level) {
      case 'CRITICAL':
        return '严重';
      case 'HIGH':
        return '高风险';
      case 'MEDIUM':
        return '中风险';
      default:
        return '低风险';
    }
  };

  const getOverallRiskColor = (score: number) => {
    if (score >= 0.7) return 'text-red-400';
    if (score >= 0.4) return 'text-yellow-400';
    return 'text-green-400';
  };

  return (
    <div className="w-80 border-r border-[#2d2d44] bg-[#0f0f1e] flex flex-col shrink-0">
      <div className="px-4 py-3 border-b border-[#2d2d44] flex items-center justify-between">
        <h2 className="text-sm font-medium text-white flex items-center gap-2">
          <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" className="text-orange-400">
            <path d="M10.29 3.86 1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z" />
            <line x1="12" y1="9" x2="12" y2="13" />
            <line x1="12" y1="17" x2="12.01" y2="17" />
          </svg>
          变更影响分析
        </h2>
        {onClose && (
          <button onClick={onClose} className="text-slate-500 hover:text-white">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
              <path d="M18 6 6 18M6 6l12 12" />
            </svg>
          </button>
        )}
      </div>

      {summary && (
        <div className="p-4 border-b border-[#2d2d44] space-y-3">
          <div className="flex items-center justify-between">
            <span className="text-xs text-slate-400">整体风险等级</span>
            <span className={`text-lg font-bold ${getOverallRiskColor(summary.overallRiskScore)}`}>
              {(summary.overallRiskScore * 100).toFixed(0)}%
            </span>
          </div>

          <div className="grid grid-cols-3 gap-2">
            <div className="text-center p-2 rounded-lg bg-red-500/10 border border-red-500/30">
              <div className="text-lg font-bold text-red-400">{summary.highRiskCount + (summary as any).criticalRiskCount || summary.highRiskCount}</div>
              <div className="text-[10px] text-red-400/70">高风险</div>
            </div>
            <div className="text-center p-2 rounded-lg bg-yellow-500/10 border border-yellow-500/30">
              <div className="text-lg font-bold text-yellow-400">{summary.mediumRiskCount}</div>
              <div className="text-[10px] text-yellow-400/70">中风险</div>
            </div>
            <div className="text-center p-2 rounded-lg bg-green-500/10 border border-green-500/30">
              <div className="text-lg font-bold text-green-400">{summary.lowRiskCount}</div>
              <div className="text-[10px] text-green-400/70">低风险</div>
            </div>
          </div>

          <div className="space-y-1">
            <div className="text-xs text-slate-400">影响范围</div>
            <div className="flex gap-4 text-xs">
              <span className="text-slate-300">
                <span className="text-brand-400 font-medium">{summary.totalChangedFiles}</span> 个文件变更
              </span>
              <span className="text-slate-300">
                <span className="text-purple-400 font-medium">{summary.totalAffectedNodes}</span> 个节点受影响
              </span>
            </div>
          </div>

          {summary.keyRecommendations && summary.keyRecommendations.length > 0 && (
            <div className="mt-3 p-3 rounded-lg bg-brand-500/10 border border-brand-500/30">
              <div className="text-[10px] uppercase tracking-wider text-brand-400 mb-2">建议</div>
              <ul className="space-y-1">
                {summary.keyRecommendations.slice(0, 3).map((rec, i) => (
                  <li key={i} className="text-xs text-slate-300 flex items-start gap-2">
                    <span className="text-brand-400 mt-0.5">•</span>
                    {rec}
                  </li>
                ))}
              </ul>
            </div>
          )}
        </div>
      )}

      <div className="flex-1 overflow-y-auto">
        <div className="px-4 py-2 text-[10px] uppercase tracking-wider text-slate-500 border-b border-[#2d2d44]/50">
          风险点列表 ({riskPoints?.length || 0})
        </div>

        {riskPoints && riskPoints.length > 0 ? (
          <div className="divide-y divide-[#2d2d44]/50">
            {riskPoints.map((risk, index) => {
              const colors = getRiskColor(risk.riskLevel);
              const isExpanded = expandedRisk === risk.qualifiedName;

              return (
                <div
                  key={risk.qualifiedName || index}
                  className={`border-l-2 ${colors.border.replace('border-', 'border-l-')}`}
                >
                  <button
                    className="w-full p-3 text-left hover:bg-white/5 transition-colors"
                    onClick={() => {
                      setExpandedRisk(isExpanded ? null : risk.qualifiedName);
                      onRiskPointClick?.(risk.qualifiedName);
                    }}
                  >
                    <div className="flex items-start gap-2">
                      <div className={`w-2 h-2 rounded-full ${colors.dot} mt-1.5 shrink-0`} />
                      <div className="flex-1 min-w-0">
                        <div className="flex items-center gap-2">
                          <span className="text-xs font-medium text-white truncate">
                            {risk.name}
                          </span>
                          <span className={`px-1.5 py-0.5 text-[9px] rounded ${colors.bg} ${colors.text}`}>
                            {getRiskLevelName(risk.riskLevel)}
                          </span>
                        </div>
                        <p className="text-[10px] text-slate-500 truncate font-mono mt-0.5">
                          {risk.qualifiedName}
                        </p>
                        <p className="text-[11px] text-slate-400 mt-1 line-clamp-2">
                          {risk.riskDescription}
                        </p>
                      </div>
                      <div className="shrink-0">
                        <span className={`text-sm font-bold ${colors.text}`}>
                          {(risk.riskScore * 100).toFixed(0)}%
                        </span>
                      </div>
                    </div>

                    {isExpanded && risk.mitigationSuggestions && (
                      <div className="mt-2 pt-2 border-t border-[#2d2d44]/50">
                        <div className="text-[10px] text-slate-500 mb-1">缓解建议:</div>
                        <ul className="space-y-1">
                          {risk.mitigationSuggestions.map((suggestion, i) => (
                            <li key={i} className="text-[11px] text-slate-400 flex items-start gap-1.5">
                              <span className="text-green-400">✓</span>
                              {suggestion}
                            </li>
                          ))}
                        </ul>
                      </div>
                    )}
                  </button>
                </div>
              );
            })}
          </div>
        ) : (
          <div className="p-8 text-center text-xs text-slate-500">
            暂无风险点数据
          </div>
        )}
      </div>
    </div>
  );
}
