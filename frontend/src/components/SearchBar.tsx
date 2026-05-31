'use client';

import { useState, useRef, useEffect } from 'react';

interface SearchBarProps {
  onSearch: (query: string) => void;
  loading: boolean;
}

export default function SearchBar({ onSearch, loading }: SearchBarProps) {
  const [query, setQuery] = useState('');
  const inputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    const handler = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key === 'k') {
        e.preventDefault();
        inputRef.current?.focus();
      }
    };
    window.addEventListener('keydown', handler);
    return () => window.removeEventListener('keydown', handler);
  }, []);

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (query.trim()) {
      onSearch(query.trim());
    }
  };

  return (
    <form onSubmit={handleSubmit} className="relative w-full">
      <div className={`relative flex items-center bg-[#1a1a2e] border border-[#2d2d44] rounded-xl transition-all duration-200 ${
        loading ? 'search-glow' : 'focus-within:border-brand-500 focus-within:search-glow'
      }`}>
        <svg className="w-4 h-4 ml-3 text-slate-500 shrink-0" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}>
          <circle cx="11" cy="11" r="8" />
          <path d="m21 21-4.3-4.3" />
        </svg>
        <input
          ref={inputRef}
          type="text"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder="搜索代码...（如：哪里处理了支付逻辑？）"
          className="w-full bg-transparent py-2 px-3 text-sm text-slate-200 placeholder-slate-500 outline-none"
        />
        <kbd className="hidden sm:inline-flex items-center gap-1 px-2 py-0.5 text-[10px] text-slate-500 bg-[#0a0a1a] rounded border border-[#2d2d44] mr-2">
          ⌘K
        </kbd>
        <button
          type="submit"
          disabled={loading || !query.trim()}
          className="px-4 py-1.5 mr-1.5 text-xs font-medium text-white bg-brand-600 hover:bg-brand-700 disabled:opacity-50 disabled:cursor-not-allowed rounded-lg transition-colors"
        >
          {loading ? '搜索中' : '搜索'}
        </button>
      </div>
    </form>
  );
}
