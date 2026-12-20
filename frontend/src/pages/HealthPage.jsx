import { useCallback, useEffect, useState } from 'react';

const initialState = {
  status: 'loading',
  data: null,
  error: null,
};

export default function HealthPage() {
  const [backend, setBackend] = useState(initialState);
  const [aiService, setAiService] = useState(initialState);
  const [checking, setChecking] = useState(false);

  const checkServices = useCallback(async () => {
    setChecking(true);
    setBackend({ status: 'loading', data: null, error: null });
    setAiService({ status: 'loading', data: null, error: null });

    try {
      const res = await fetch('/api/health');
      const data = await res.json();
      if (!res.ok) {
        throw new Error(data.message || `HTTP ${res.status}`);
      }
      setBackend({ status: 'ok', data, error: null });
    } catch (err) {
      setBackend({ status: 'error', data: null, error: err.message });
    }

    try {
      const res = await fetch('/ai/health');
      const data = await res.json();
      if (!res.ok) {
        throw new Error(data.detail || `HTTP ${res.status}`);
      }
      setAiService({ status: 'ok', data, error: null });
    } catch (err) {
      setAiService({ status: 'error', data: null, error: err.message });
    }

    setChecking(false);
  }, []);

  useEffect(() => {
    checkServices();
  }, [checkServices]);

  return (
    <main className="container">
      <header className="header">
        <div>
          <h1>SmartBiz — System Health Check</h1>
          <p className="subtitle">
            Verifying React Frontend, Spring Boot Backend, MySQL Database, and Python FastAPI Service
          </p>
        </div>
        <button className="btn" onClick={checkServices} disabled={checking}>
          {checking ? 'Checking...' : 'Re-check Services'}
        </button>
      </header>

      <section className="grid">
        <article className="card">
          <div className="card-header">
            <h2 className="card-title">React Frontend</h2>
            <span className="badge badge-ok">RUNNING</span>
          </div>
          <p className="meta">Vite + React is serving properly on port 5173.</p>
          <pre className="json-box">
            {JSON.stringify({ service: 'smartbiz-frontend', status: 'UP', port: 5173 }, null, 2)}
          </pre>
        </article>

        <article className="card">
          <div className="card-header">
            <h2 className="card-title">Spring Boot + MySQL</h2>
            <span
              className={`badge ${
                backend.status === 'ok'
                  ? 'badge-ok'
                  : backend.status === 'error'
                  ? 'badge-err'
                  : 'badge-loading'
              }`}
            >
              {backend.status === 'ok'
                ? 'CONNECTED'
                : backend.status === 'error'
                ? 'UNREACHABLE'
                : 'CHECKING'}
            </span>
          </div>
          <p className="meta">Endpoint: GET /api/health (proxied to :8080)</p>
          <pre className="json-box">
            {backend.data
              ? JSON.stringify(backend.data, null, 2)
              : backend.error
              ? `Error: ${backend.error}`
              : 'Loading...'}
          </pre>
        </article>

        <article className="card">
          <div className="card-header">
            <h2 className="card-title">Python FastAPI Service</h2>
            <span
              className={`badge ${
                aiService.status === 'ok'
                  ? 'badge-ok'
                  : aiService.status === 'error'
                  ? 'badge-err'
                  : 'badge-loading'
              }`}
            >
              {aiService.status === 'ok'
                ? 'CONNECTED'
                : aiService.status === 'error'
                ? 'UNREACHABLE'
                : 'CHECKING'}
            </span>
          </div>
          <p className="meta">Endpoint: GET /ai/health (proxied to :8000)</p>
          <pre className="json-box">
            {aiService.data
              ? JSON.stringify(aiService.data, null, 2)
              : aiService.error
              ? `Error: ${aiService.error}`
              : 'Loading...'}
          </pre>
        </article>
      </section>
    </main>
  );
}
