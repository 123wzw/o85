'use client';

import { useEffect, useRef, useCallback } from 'react';
import { GraphNode, GraphEdge } from '@/types';

interface GraphViewProps {
  nodes: GraphNode[];
  edges: GraphEdge[];
  highlightedNodes: Set<string>;
  nodeScores?: Record<string, number>;
  onNodeClick: (node: GraphNode) => void;
}

interface SimNode extends GraphNode {
  x: number;
  y: number;
  vx: number;
  vy: number;
}

export default function GraphView({ nodes, edges, highlightedNodes, nodeScores, onNodeClick }: GraphViewProps) {
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const simNodesRef = useRef<SimNode[]>([]);
  const animRef = useRef<number>(0);
  const dragRef = useRef<{ nodeId: string | null; offsetX: number; offsetY: number }>({
    nodeId: null,
    offsetX: 0,
    offsetY: 0,
  });
  const panRef = useRef({ x: 0, y: 0 });
  const scaleRef = useRef(1);

  const initSimNodes = useCallback(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const cx = canvas.width / 2;
    const cy = canvas.height / 2;
    simNodesRef.current = nodes.map((n, i) => ({
      ...n,
      x: cx + (Math.random() - 0.5) * 400,
      y: cy + (Math.random() - 0.5) * 400,
      vx: 0,
      vy: 0,
    }));
  }, [nodes]);

  const simulate = useCallback(() => {
    const simNodes = simNodesRef.current;
    if (simNodes.length === 0) return;

    const repulsion = 5000;
    const attraction = 0.005;
    const damping = 0.85;
    const centerForce = 0.01;

    const canvas = canvasRef.current;
    if (!canvas) return;
    const cx = canvas.width / 2;
    const cy = canvas.height / 2;

    for (let i = 0; i < simNodes.length; i++) {
      for (let j = i + 1; j < simNodes.length; j++) {
        const dx = simNodes[i].x - simNodes[j].x;
        const dy = simNodes[i].y - simNodes[j].y;
        const dist = Math.sqrt(dx * dx + dy * dy) || 1;
        const force = repulsion / (dist * dist);
        const fx = (dx / dist) * force;
        const fy = (dy / dist) * force;
        simNodes[i].vx += fx;
        simNodes[i].vy += fy;
        simNodes[j].vx -= fx;
        simNodes[j].vy -= fy;
      }
    }

    for (const edge of edges) {
      const source = simNodes.find(n => n.id === edge.source);
      const target = simNodes.find(n => n.id === edge.target);
      if (source && target) {
        const dx = target.x - source.x;
        const dy = target.y - source.y;
        source.vx += dx * attraction;
        source.vy += dy * attraction;
        target.vx -= dx * attraction;
        target.vy -= dy * attraction;
      }
    }

    for (const node of simNodes) {
      if (dragRef.current.nodeId === node.id) continue;
      node.vx += (cx - node.x) * centerForce;
      node.vy += (cy - node.y) * centerForce;
      node.vx *= damping;
      node.vy *= damping;
      node.x += node.vx;
      node.y += node.vy;
    }
  }, [edges]);

  const draw = useCallback(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    const dpr = window.devicePixelRatio || 1;
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    ctx.save();
    ctx.scale(dpr * scaleRef.current, dpr * scaleRef.current);
    ctx.translate(panRef.current.x, panRef.current.y);

    for (const edge of edges) {
      const source = simNodesRef.current.find(n => n.id === edge.source);
      const target = simNodesRef.current.find(n => n.id === edge.target);
      if (source && target) {
        ctx.beginPath();
        ctx.moveTo(source.x, source.y);
        ctx.lineTo(target.x, target.y);
        ctx.strokeStyle = edge.type === 'CALLS'
          ? 'rgba(139, 92, 246, 0.3)'
          : 'rgba(99, 102, 241, 0.3)';
        ctx.lineWidth = 1.5;
        ctx.stroke();

        const midX = (source.x + target.x) / 2;
        const midY = (source.y + target.y) / 2;
        const angle = Math.atan2(target.y - source.y, target.x - source.x);
        ctx.beginPath();
        ctx.moveTo(midX + 6 * Math.cos(angle - 0.4), midY + 6 * Math.sin(angle - 0.4));
        ctx.lineTo(midX, midY);
        ctx.lineTo(midX + 6 * Math.cos(angle + 0.4), midY + 6 * Math.sin(angle + 0.4));
        ctx.strokeStyle = edge.type === 'CALLS'
          ? 'rgba(139, 92, 246, 0.5)'
          : 'rgba(99, 102, 241, 0.5)';
        ctx.lineWidth = 1;
        ctx.stroke();
      }
    }

    for (const node of simNodesRef.current) {
      const isHighlighted = highlightedNodes.has(node.id);
      const score = nodeScores?.[node.id];
      const riskLevel = node.riskLevel;
      const changeStatus = node.changeStatus;
      const riskScore = node.riskScore || 0;

      const baseRadius = score ? 8 + score * 12 : (riskScore ? 8 + riskScore * 12 : 10);
      const radius = isHighlighted ? baseRadius + 4 : baseRadius;
      const nodeType = node.type || (node.labels?.includes('Class') ? 'CLASS' : 'METHOD');

      let fillColor = '#6366f1';
      let glowColor = 'rgba(99, 102, 241, 0.15)';
      let strokeColor = '#6366f1';
      let showGlow = false;

      if (changeStatus === 'CHANGED') {
        fillColor = '#8b5cf6';
        glowColor = 'rgba(139, 92, 246, 0.2)';
        strokeColor = '#a78bfa';
        showGlow = true;
      } else if (riskLevel === 'CRITICAL') {
        fillColor = '#ef4444';
        glowColor = 'rgba(239, 68, 68, 0.25)';
        strokeColor = '#f87171';
        showGlow = true;
      } else if (riskLevel === 'HIGH') {
        fillColor = '#f97316';
        glowColor = 'rgba(249, 115, 22, 0.2)';
        strokeColor = '#fb923c';
        showGlow = true;
      } else if (riskLevel === 'MEDIUM') {
        fillColor = '#eab308';
        glowColor = 'rgba(234, 179, 8, 0.15)';
        strokeColor = '#facc15';
        showGlow = true;
      } else if (riskLevel === 'LOW') {
        fillColor = '#22c55e';
        glowColor = 'rgba(34, 197, 94, 0.1)';
        strokeColor = '#4ade80';
        showGlow = true;
      } else {
        if (nodeType === 'METHOD') fillColor = '#8b5cf6';
        if (nodeType === 'INTERFACE') fillColor = '#06b6d4';
        if (score && score >= 0.7) fillColor = '#10b981';
        if (score && score >= 0.5 && score < 0.7) fillColor = '#f59e0b';
        if (isHighlighted) fillColor = '#f59e0b';
        if (isHighlighted || (score && score > 0.5)) showGlow = true;
      }

      if (showGlow) {
        ctx.beginPath();
        ctx.arc(node.x, node.y, radius + 8, 0, Math.PI * 2);
        ctx.fillStyle = isHighlighted
          ? 'rgba(245, 158, 11, 0.15)'
          : glowColor;
        ctx.fill();
      }

      ctx.beginPath();
      ctx.arc(node.x, node.y, radius, 0, Math.PI * 2);
      ctx.fillStyle = fillColor;
      ctx.fill();

      if (showGlow) {
        ctx.strokeStyle = strokeColor;
        ctx.lineWidth = 2;
        ctx.stroke();
      }

      const shouldShowLabel = isHighlighted || showGlow || (score && score > 0.4) || simNodesRef.current.length < 30;
      if (shouldShowLabel && node.name) {
        ctx.fillStyle = isHighlighted ? '#fef3c7' : (riskLevel ? '#e2e8f0' : '#e2e8f0');
        const fontWeight = (isHighlighted || showGlow) ? 'bold ' : '';
        const fontSize = 10 + ((score || riskScore || 0) * 4);
        ctx.font = `${fontWeight}${fontSize}px system-ui`;
        ctx.textAlign = 'center';
        ctx.textBaseline = 'middle';
        const label = node.name.length > 12 ? node.name.substring(0, 12) + '…' : node.name;
        ctx.fillText(label, node.x, node.y + radius + 14);
      }
    }

    ctx.restore();
  }, [edges, highlightedNodes, nodeScores]);

  const animate = useCallback(() => {
    simulate();
    draw();
    animRef.current = requestAnimationFrame(animate);
  }, [simulate, draw]);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;

    const resize = () => {
      const rect = canvas.parentElement!.getBoundingClientRect();
      const dpr = window.devicePixelRatio || 1;
      canvas.width = rect.width * dpr;
      canvas.height = rect.height * dpr;
      canvas.style.width = rect.width + 'px';
      canvas.style.height = rect.height + 'px';
    };

    resize();
    window.addEventListener('resize', resize);
    return () => window.removeEventListener('resize', resize);
  }, []);

  useEffect(() => {
    initSimNodes();
    animRef.current = requestAnimationFrame(animate);
    return () => cancelAnimationFrame(animRef.current);
  }, [initSimNodes, animate]);

  const findNodeAt = useCallback((x: number, y: number): SimNode | null => {
    const canvas = canvasRef.current;
    if (!canvas) return null;
    const dpr = window.devicePixelRatio || 1;
    const mx = (x * dpr) / scaleRef.current - panRef.current.x;
    const my = (y * dpr) / scaleRef.current - panRef.current.y;
    for (const node of simNodesRef.current) {
      const dx = node.x - mx;
      const dy = node.y - my;
      if (dx * dx + dy * dy < 225) return node;
    }
    return null;
  }, []);

  const handleMouseDown = useCallback((e: React.MouseEvent) => {
    const node = findNodeAt(e.nativeEvent.offsetX, e.nativeEvent.offsetY);
    if (node) {
      dragRef.current.nodeId = node.id;
    }
  }, [findNodeAt]);

  const handleMouseMove = useCallback((e: React.MouseEvent) => {
    if (dragRef.current.nodeId) {
      const canvas = canvasRef.current;
      if (!canvas) return;
      const dpr = window.devicePixelRatio || 1;
      const node = simNodesRef.current.find(n => n.id === dragRef.current.nodeId);
      if (node) {
        node.x = (e.nativeEvent.offsetX * dpr) / scaleRef.current - panRef.current.x;
        node.y = (e.nativeEvent.offsetY * dpr) / scaleRef.current - panRef.current.y;
      }
    }
  }, [findNodeAt]);

  const handleMouseUp = useCallback((e: React.MouseEvent) => {
    if (dragRef.current.nodeId) {
      const node = simNodesRef.current.find(n => n.id === dragRef.current.nodeId);
      if (node) {
        onNodeClick(node);
      }
      dragRef.current.nodeId = null;
    }
  }, [onNodeClick]);

  return (
    <canvas
      ref={canvasRef}
      className="w-full h-full cursor-grab active:cursor-grabbing"
      onMouseDown={handleMouseDown}
      onMouseMove={handleMouseMove}
      onMouseUp={handleMouseUp}
    />
  );
}
