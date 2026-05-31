'use client';

import { useState } from 'react';

interface RepoScannerProps {
  onScanComplete: () => void;
}

export default function RepoScanner({ onScanComplete }: RepoScannerProps) {
  const [open, setOpen] = useState(false);
  const [repoUrl, setRepoUrl] = useState('');
  const [branch, setBranch] = useState('main');
  const [scanning, setScanning] = useState(false);
  const [message, setMessage] = useState('');

  const handleScan = async () => {
    if (!repoUrl.trim()) return;
    setScanning(true);
    setMessage('');
    try {
      const res = await fetch('/api/repo/scan', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ repoUrl, branch }),
      });
      const data = await res.json();
      if (data.status === 'success') {
        setMessage('扫描完成！');
        onScanComplete();
      } else {
        setMessage(data.message || '扫描失败');
      }
    } catch (err) {
      setMessage('扫描失败，请检查后端服务');
    } finally {
      setScanning(false);
    }
  };

  return (
    <div className="relative">
      <button
        onClick={() => setOpen(!open)}
        className="flex items-center gap-2 px-3 py-1.5 text-xs font-medium text-slate-300 bg-[#1a1a2e] border border-[#2d2d44] rounded-lg hover:border-brand-500 transition-colors"
      >
        <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
          <path d="M15 22v-4a4.8 4.8 0 0 0-1-3.5c3 0 6-2 6-5.5.08-1.25-.27-2.48-1-3.5.28-1.15.28-2.35 0-3.5 0 0-1 0-3 1.5-2.64-.5-5.36-.5-8 0C6 2 5 2 5 2c-.3 1.15-.3 2.35 0 3.5A5.403 5.403 0 0 0 4 9c0 3.5 3 5.5 6 5.5-.39.49-.68 1.05-.85 1.65-.17.6-.22 1.23-.15 1.85v4" />
          <path d="M9 18c-4.51 2-5-2-7-2" />
        </svg>
        扫描仓库
      </button>

      {open && (
        <div className="absolute right-0 top-full mt-2 w-80 bg-[#1a1a2e] border border-[#2d2d44] rounded-xl shadow-2xl z-50 p-4">
          <h3 className="text-sm font-medium text-white mb-3">扫描 Git 仓库</h3>
          <div className="space-y-3">
            <div>
              <label className="text-[10px] uppercase tracking-wider text-slate-500 mb-1 block">
                仓库地址
              </label>
              <input
                type="text"
                value={repoUrl}
                onChange={(e) => setRepoUrl(e.target.value)}
                placeholder="https://github.com/user/repo.git"
                className="w-full bg-[#0a0a1a] border border-[#2d2d44] rounded-lg px-3 py-2 text-xs text-slate-200 placeholder-slate-600 outline-none focus:border-brand-500 transition-colors"
              />
            </div>
            <div>
              <label className="text-[10px] uppercase tracking-wider text-slate-500 mb-1 block">
                分支
              </label>
              <input
                type="text"
                value={branch}
                onChange={(e) => setBranch(e.target.value)}
                placeholder="main"
                className="w-full bg-[#0a0a1a] border border-[#2d2d44] rounded-lg px-3 py-2 text-xs text-slate-200 placeholder-slate-600 outline-none focus:border-brand-500 transition-colors"
              />
            </div>
            {message && (
              <p className={`text-xs ${message.includes('完成') ? 'text-green-400' : 'text-red-400'}`}>
                {message}
              </p>
            )}
            <button
              onClick={handleScan}
              disabled={scanning || !repoUrl.trim()}
              className="w-full py-2 text-xs font-medium text-white bg-brand-600 hover:bg-brand-700 disabled:opacity-50 disabled:cursor-not-allowed rounded-lg transition-colors"
            >
              {scanning ? '扫描中...' : '开始扫描'}
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
