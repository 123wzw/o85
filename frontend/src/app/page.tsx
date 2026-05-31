'use client';

import { useState, useCallback, useEffect } from 'react';
import GraphView from '@/components/GraphView';
import CodePanel from '@/components/CodePanel';
import SearchBar from '@/components/SearchBar';
import RepoScanner from '@/components/RepoScanner';
import SearchResults from '@/components/SearchResults';
import ImpactAnalysisPanel from '@/components/ImpactAnalysisPanel';
import ImpactAnalysisDialog from '@/components/ImpactAnalysisDialog';
import ModelManagerDialog from '@/components/ModelManagerDialog';
import {
  GraphNode,
  GraphEdge,
  SearchResponse,
  NodeMatch,
  ImpactAnalysisResult,
  ImpactAnalysisRequest,
} from '@/types';

export default function Home() {
  const [nodes, setNodes] = useState<GraphNode[]>([]);
  const [edges, setEdges] = useState<GraphEdge[]>([]);
  const [selectedNode, setSelectedNode] = useState<GraphNode | null>(null);
  const [highlightedNodes, setHighlightedNodes] = useState<Set<string>>(new Set());
  const [loading, setLoading] = useState(false);
  const [searchQuery, setSearchQuery] = useState('');
  const [nodeMatches, setNodeMatches] = useState<NodeMatch[]>([]);

  const [showImpactAnalysis, setShowImpactAnalysis] = useState(false);
  const [impactResult, setImpactResult] = useState<ImpactAnalysisResult | null>(null);
  const [showModelManager, setShowModelManager] = useState(false);

  const handleSearch = useCallback(async (query: string) => {
    if (!query.trim()) return;
    setLoading(true);
    setSearchQuery(query);
    setShowImpactAnalysis(false);
    setImpactResult(null);
    try {
      const res = await fetch(`/api/search?q=${encodeURIComponent(query)}`);
      const data: SearchResponse = await res.json();
      if (data.graphData) {
        const graphNodes = (data.graphData.nodes || []) as GraphNode[];
        const graphEdges = (data.graphData.edges || []) as GraphEdge[];
        setNodes(graphNodes);
        setEdges(graphEdges);
        setHighlightedNodes(new Set(graphNodes.map(n => n.id)));
        setNodeMatches(data.nodeMatches || []);
      }
    } catch (err) {
      console.error('Search failed:', err);
    } finally {
      setLoading(false);
    }
  }, []);

  const handleLoadGraph = useCallback(async (repository?: string) => {
    setLoading(true);
    try {
      const url = repository
        ? `/api/graph?repository=${encodeURIComponent(repository)}`
        : '/api/graph';
      const res = await fetch(url);
      const data = await res.json();
      setNodes(data.nodes || []);
      setEdges(data.edges || []);
      setHighlightedNodes(new Set());
      setNodeMatches([]);
      setShowImpactAnalysis(false);
      setImpactResult(null);
    } catch (err) {
      console.error('Failed to load graph:', err);
    } finally {
      setLoading(false);
    }
  }, []);

  const handleNodeClick = useCallback((node: GraphNode) => {
    setSelectedNode(node);
  }, []);

  const handleResultClick = useCallback((nodeId: string) => {
    const node = nodes.find(n => n.id === nodeId);
    if (node) {
      setSelectedNode(node);
      setHighlightedNodes(prev => {
        const next = new Set(prev);
        next.add(nodeId);
        return next;
      });
    }
  }, [nodes]);

  const handleImpactAnalyze = async (request: ImpactAnalysisRequest): Promise<ImpactAnalysisResult> => {
    setLoading(true);
    try {
      const res = await fetch('/api/impact/quick', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(request),
      });
      const data = await res.json();
      return data as ImpactAnalysisResult;
    } finally {
      setLoading(false);
    }
  };

  const handleImpactResult = (result: ImpactAnalysisResult) => {
    setImpactResult(result);
    setShowImpactAnalysis(true);
    setShowImpactAnalysis(true);

    if (result.graphData) {
      setNodes(result.graphData.nodes || []);
      setEdges(result.graphData.edges || []);
      setHighlightedNodes(new Set((result.graphData.nodes || []).map((n: GraphNode) => n.id)));
    }
    setNodeMatches([]);
    setSearchQuery('');
  };

  const handleRiskPointClick = useCallback((qualifiedName: string) => {
    const node = nodes.find(n => n.qualifiedName === qualifiedName);
    if (node) {
      setSelectedNode(node);
    }
  }, [nodes]);

  useEffect(() => {
    handleLoadGraph();
  }, [handleLoadGraph]);

  return (
    <div className="h-screen flex flex-col bg-[#0a0a1a]">
      <header className="border-b border-[#2d2d44] px-6 py-3 flex items-center gap-6 bg-[#111827]/80 backdrop-blur-sm">
        <div className="flex items-center gap-3">
          <div className="w-8 h-8 rounded-lg bg-brand-600 flex items-center justify-center">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="white" strokeWidth="2">
              <circle cx="11" cy="11" r="8" />
              <path d="m21 21-4.3-4.3" />
            </svg>
          </div>
          <h1 className="text-lg font-semibold text-white tracking-tight">CodeSearch</h1>
          <span className="text-xs text-slate-500 hidden sm:inline">智能代码搜索引擎</span>
        </div>
        <div className="flex-1 max-w-2xl">
          <SearchBar onSearch={handleSearch} loading={loading} />
        </div>
        <div className="flex items-center gap-2">
          <button
            onClick={() => setShowModelManager(true)}
            className="flex items-center gap-2 px-3 py-1.5 text-xs font-medium text-purple-300 bg-purple-500/10 border border-purple-500/30 rounded-lg hover:bg-purple-500/20 transition-colors"
          >
            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
              <path d="M12 2L2 7l10 5 10-5-10-5z" />
              <path d="M2 17l10 5 10-5" />
              <path d="M2 12l10 5 10-5" />
            </svg>
            模型
          </button>
          <ImpactAnalysisDialog onAnalyze={handleImpactAnalyze} onResult={handleImpactResult} />
          <RepoScanner onScanComplete={() => handleLoadGraph()} />
        </div>
      </header>

      <main className="flex-1 flex overflow-hidden">
        {showImpactAnalysis && impactResult ? (
          <ImpactAnalysisPanel
            summary={impactResult.summary}
            riskPoints={impactResult.riskPoints}
            onRiskPointClick={handleRiskPointClick}
            onClose={() => {
              setShowImpactAnalysis(false);
              setImpactResult(null);
            }}
          />
        ) : (
          <SearchResults
            matches={nodeMatches}
            query={searchQuery}
            onNodeClick={handleResultClick}
            highlightedNodeId={selectedNode?.id}
          />
        )}

        <div className="flex-1 relative">
          <GraphView
            nodes={nodes}
            edges={edges}
            highlightedNodes={highlightedNodes}
            nodeScores={Object.fromEntries(nodeMatches.map(m => [m.node.id, m.score]))}
            onNodeClick={handleNodeClick}
          />
          {loading && (
            <div className="absolute inset-0 flex items-center justify-center bg-black/30 backdrop-blur-sm z-10">
              <div className="flex items-center gap-3 bg-[#1a1a2e] px-6 py-3 rounded-xl border border-[#2d2d44]">
                <div className="w-5 h-5 border-2 border-brand-500 border-t-transparent rounded-full animate-spin" />
                <span className="text-sm text-slate-300">
                  {impactResult ? '分析中...' : '混合检索中...'}
                </span>
              </div>
            </div>
          )}
          {nodes.length > 0 && (
            <div className="absolute bottom-4 left-4 flex flex-col gap-2">
              <div className="bg-[#1a1a2e]/90 backdrop-blur-sm border border-[#2d2d44] rounded-lg px-3 py-2 text-xs text-slate-400">
                {nodes.length} 个节点 · {edges.length} 条边
              </div>
              {searchQuery && (
                <div className="bg-brand-500/20 backdrop-blur-sm border border-brand-500/30 rounded-lg px-3 py-2 text-xs text-brand-300">
                  搜索: &quot;{searchQuery}&quot; · {nodeMatches.length} 个匹配
                </div>
              )}
              {impactResult && (
                <div className="bg-orange-500/20 backdrop-blur-sm border border-orange-500/30 rounded-lg px-3 py-2 text-xs text-orange-300">
                  变更影响分析 · 风险等级 {(impactResult.summary.overallRiskScore * 100).toFixed(0)}%
                </div>
              )}
            </div>
          )}
          {showImpactAnalysis && (
            <div className="absolute top-4 left-4 flex gap-2">
              <div className="flex items-center gap-1.5 px-2 py-1 rounded bg-purple-500/20 border border-purple-500/30 text-[10px] text-purple-300">
                <span className="w-2 h-2 rounded-full bg-purple-500" /> 变更
              </div>
              <div className="flex items-center gap-1.5 px-2 py-1 rounded bg-red-500/20 border border-red-500/30 text-[10px] text-red-300">
                <span className="w-2 h-2 rounded-full bg-red-500" /> 严重风险
              </div>
              <div className="flex items-center gap-1.5 px-2 py-1 rounded bg-orange-500/20 border border-orange-500/30 text-[10px] text-orange-300">
                <span className="w-2 h-2 rounded-full bg-orange-500" /> 高风险
              </div>
              <div className="flex items-center gap-1.5 px-2 py-1 rounded bg-yellow-500/20 border border-yellow-500/30 text-[10px] text-yellow-300">
                <span className="w-2 h-2 rounded-full bg-yellow-500" /> 中风险
              </div>
            </div>
          )}
        </div>

        <CodePanel node={selectedNode} onClose={() => setSelectedNode(null)} />
      </main>

      {showModelManager && (
        <ModelManagerDialog onClose={() => setShowModelManager(false)} />
      )}
    </div>
  );
}
