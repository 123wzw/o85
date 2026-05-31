export interface GraphNode {
  id: string;
  name: string;
  qualifiedName?: string;
  type?: string;
  filePath?: string;
  startLine?: number;
  endLine?: number;
  sourceCode?: string;
  language?: string;
  repository?: string;
  labels?: string[];
  x?: number;
  y?: number;
  keywordScore?: number;
  finalScore?: number;
  changeStatus?: 'CHANGED' | 'AFFECTED';
  riskLevel?: 'CRITICAL' | 'HIGH' | 'MEDIUM' | 'LOW' | 'CHANGED';
  riskScore?: number;
}

export interface GraphEdge {
  id: string;
  source: string;
  target: string;
  type?: string;
  filePath?: string;
  lineNumber?: number;
  sourceQName?: string;
  targetQName?: string;
}

export interface SearchResponse {
  query: string;
  nodeMatches: NodeMatch[];
  callPaths: CallPath[];
  graphData: {
    nodes: GraphNode[];
    edges: GraphEdge[];
    scores?: Record<string, number>;
  };
}

export interface NodeMatch {
  node: GraphNode;
  score: number;
  matchReason: string;
}

export interface CallPath {
  nodes: GraphNode[];
  relations: { callerId: string; calleeId: string; callType: string }[];
  description: string;
}

export interface ImpactAnalysisRequest {
  repoUrl?: string;
  baseBranch?: string;
  prBranch?: string;
  changedFiles?: string[];
  prTitle?: string;
  prDescription?: string;
  repository?: string;
}

export interface ImpactAnalysisResult {
  prId: string;
  changedFiles: ChangedFile[];
  affectedNodes: AffectedNode[];
  riskPoints: RiskPoint[];
  affectedCallChains: CallChain[];
  summary: ImpactSummary;
  graphData: {
    nodes: GraphNode[];
    edges: GraphEdge[];
  };
}

export interface ChangedFile {
  filePath: string;
  changeType: string;
  linesAdded?: number;
  linesRemoved?: number;
  changedMethods?: string[];
  changedClasses?: string[];
}

export interface AffectedNode {
  nodeId: string;
  qualifiedName: string;
  name: string;
  type?: string;
  filePath?: string;
  impactScore: number;
  impactReason: string;
  distanceFromChange: number;
  affectedBy: string[];
}

export interface RiskPoint {
  nodeId: string;
  qualifiedName: string;
  name: string;
  riskLevel: 'CRITICAL' | 'HIGH' | 'MEDIUM' | 'LOW';
  riskDescription: string;
  riskScore: number;
  mitigationSuggestions: string[];
}

export interface CallChain {
  nodes: GraphNode[];
  chainType: string;
  impactScore: number;
  description: string;
}

export interface ImpactSummary {
  totalChangedFiles: number;
  totalAffectedNodes: number;
  highRiskCount: number;
  mediumRiskCount: number;
  lowRiskCount: number;
  keyRecommendations: string[];
  overallRiskScore: number;
}

export interface EmbeddingModelInfo {
  modelId: string;
  modelName: string;
  modelPath?: string;
  modelType?: string;
  dimension: number;
  description?: string;
  isActive: boolean;
  isPrivate?: boolean;
  createdAt?: string;
  lastUsedAt?: string;
  indexSize?: number;
  supportedLanguages?: string[];
}
