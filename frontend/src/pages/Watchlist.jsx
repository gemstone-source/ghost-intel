import { useState, useEffect, useCallback } from 'react';
import apiClient from '../services/apiClient';
import LoadingSpinner from '../components/LoadingSpinner';
import { Shield, X, Check } from '../lib/icons';

function Watchlist() {
  const [entries, setEntries] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [newKeyword, setNewKeyword] = useState('');
  const [newAliases, setNewAliases] = useState('');
  const [adding, setAdding] = useState(false);
  const [editingId, setEditingId] = useState(null);
  const [editKeyword, setEditKeyword] = useState('');
  const [editAliases, setEditAliases] = useState('');
  const [saving, setSaving] = useState(false);

  const fetchEntries = useCallback(async () => {
    try {
      setLoading(true);
      setError(null);
      const { data } = await apiClient.get('/api/watchlist');
      setEntries(data || []);
    } catch (err) {
      setError(err.message || 'Failed to fetch watchlist');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => { fetchEntries(); }, [fetchEntries]);

  const handleAdd = async () => {
    if (!newKeyword.trim()) return;
    try {
      setAdding(true);
      const aliases = newAliases
        .split(',')
        .map((s) => s.trim())
        .filter((s) => s.length > 0);
      await apiClient.post('/api/watchlist', { keyword: newKeyword.trim(), aliases });
      setNewKeyword('');
      setNewAliases('');
      await fetchEntries();
    } catch (err) {
      setError(err.message || 'Failed to add entry');
    } finally {
      setAdding(false);
    }
  };

  const handleDelete = async (id) => {
    try {
      await apiClient.del(`/api/watchlist/${id}`);
      await fetchEntries();
    } catch (err) {
      setError(err.message || 'Failed to delete entry');
    }
  };

  const startEdit = (entry) => {
    setEditingId(entry.id);
    setEditKeyword(entry.keyword);
    setEditAliases((entry.aliases || []).join(', '));
  };

  const cancelEdit = () => {
    setEditingId(null);
    setEditKeyword('');
    setEditAliases('');
  };

  const handleSaveEdit = async (id) => {
    try {
      setSaving(true);
      const aliases = editAliases
        .split(',')
        .map((s) => s.trim())
        .filter((s) => s.length > 0);
      await apiClient.put(`/api/watchlist/${id}`, {
        keyword: editKeyword.trim(),
        aliases,
      });
      cancelEdit();
      await fetchEntries();
    } catch (err) {
      setError(err.message || 'Failed to update entry');
    } finally {
      setSaving(false);
    }
  };

  const inputStyle = {
    width: '100%',
    padding: 'var(--space-2) var(--space-3)',
    borderRadius: 'var(--radius-md)',
    border: '1px solid var(--border-primary)',
    backgroundColor: 'var(--bg-secondary)',
    color: 'var(--text-primary)',
    fontSize: 'var(--text-sm)',
    fontFamily: 'var(--font-mono)',
    outline: 'none',
  };

  const btnStyle = {
    padding: 'var(--space-2) var(--space-4)',
    borderRadius: 'var(--radius-md)',
    border: '1px solid var(--border-primary)',
    backgroundColor: 'var(--bg-tertiary)',
    color: 'var(--accent-cyan)',
    cursor: 'pointer',
    fontSize: 'var(--text-sm)',
    fontFamily: 'var(--font-mono)',
  };

  return (
    <div style={{ padding: 'var(--space-6)', maxWidth: '900px', margin: '0 auto' }}>
      <div style={{ display: 'flex', alignItems: 'center', gap: 'var(--space-3)', marginBottom: 'var(--space-2)' }}>
        <Shield size={24} style={{ color: 'var(--accent-cyan)' }} />
        <h1 style={{ fontSize: 'var(--text-2xl)', fontWeight: 700, color: 'var(--text-primary)', margin: 0 }}>
          Watchlist
        </h1>
      </div>
      <p style={{ color: 'var(--text-secondary)', fontSize: 'var(--text-sm)', marginBottom: 'var(--space-5)' }}>
        Keywords and products to watch. Articles and CVEs matching these terms are flagged as "Relevant" and can trigger alerts.
      </p>

      {error && (
        <div style={{ padding: 'var(--space-4)', backgroundColor: 'rgba(255,107,107,0.1)', borderRadius: 'var(--radius-md)', color: '#ff6b6b', marginBottom: 'var(--space-4)' }}>
          {error}
        </div>
      )}

      <div style={{
        padding: 'var(--space-4)',
        backgroundColor: 'var(--bg-secondary)',
        borderRadius: 'var(--radius-md)',
        border: '1px solid var(--border-primary)',
        marginBottom: 'var(--space-5)',
      }}>
        <h2 style={{ fontSize: 'var(--text-base)', fontWeight: 600, color: 'var(--text-primary)', marginBottom: 'var(--space-3)' }}>
          Add New Entry
        </h2>
        <div style={{ display: 'flex', gap: 'var(--space-3)', flexDirection: 'column' }}>
          <input
            type="text"
            value={newKeyword}
            onChange={(e) => setNewKeyword(e.target.value)}
            onKeyDown={(e) => { if (e.key === 'Enter' && newKeyword.trim()) handleAdd(); }}
            placeholder="Keyword or product name (e.g. OpenSSH, GitLab, Harbor)"
            style={inputStyle}
            onFocus={(e) => { e.target.style.borderColor = 'var(--accent-green)'; }}
            onBlur={(e) => { e.target.style.borderColor = 'var(--border-primary)'; }}
          />
          <input
            type="text"
            value={newAliases}
            onChange={(e) => setNewAliases(e.target.value)}
            placeholder="Aliases (comma-separated, e.g. opensshd, sshd, OpenSSH daemon)"
            style={inputStyle}
            onFocus={(e) => { e.target.style.borderColor = 'var(--accent-green)'; }}
            onBlur={(e) => { e.target.style.borderColor = 'var(--border-primary)'; }}
          />
          <button
            onClick={handleAdd}
            disabled={adding || !newKeyword.trim()}
            style={{
              ...btnStyle,
              opacity: adding || !newKeyword.trim() ? 0.5 : 1,
              cursor: adding || !newKeyword.trim() ? 'not-allowed' : 'pointer',
              alignSelf: 'flex-start',
            }}
          >
            {adding ? 'Adding...' : '+ Add Entry'}
          </button>
        </div>
      </div>

      {loading ? (
        <LoadingSpinner />
      ) : entries.length === 0 ? (
        <div style={{ textAlign: 'center', padding: 'var(--space-8)', color: 'var(--text-muted)' }}>
          No watchlist entries yet. Add keywords above to start tracking relevant articles and CVEs.
        </div>
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 'var(--space-3)' }}>
          {entries.map((entry) => (
            <div
              key={entry.id}
              style={{
                padding: 'var(--space-4)',
                backgroundColor: 'var(--bg-secondary)',
                borderRadius: 'var(--radius-md)',
                border: '1px solid var(--border-primary)',
                borderLeft: '3px solid var(--accent-cyan)',
              }}
            >
              {editingId === entry.id ? (
                <div style={{ display: 'flex', gap: 'var(--space-3)', flexDirection: 'column' }}>
                  <input
                    type="text"
                    value={editKeyword}
                    onChange={(e) => setEditKeyword(e.target.value)}
                    style={inputStyle}
                  />
                  <input
                    type="text"
                    value={editAliases}
                    onChange={(e) => setEditAliases(e.target.value)}
                    placeholder="Aliases (comma-separated)"
                    style={inputStyle}
                  />
                  <div style={{ display: 'flex', gap: 'var(--space-2)' }}>
                    <button
                      onClick={() => handleSaveEdit(entry.id)}
                      disabled={saving}
                      style={{ ...btnStyle, display: 'flex', alignItems: 'center', gap: 'var(--space-1)' }}
                    >
                      <Check size={14} /> {saving ? 'Saving...' : 'Save'}
                    </button>
                    <button
                      onClick={cancelEdit}
                      style={{ ...btnStyle, color: 'var(--text-secondary)' }}
                    >
                      Cancel
                    </button>
                  </div>
                </div>
              ) : (
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: 'var(--space-3)' }}>
                  <div style={{ flex: 1, minWidth: 0 }}>
                    <div style={{
                      color: 'var(--text-primary)',
                      fontSize: 'var(--text-base)',
                      fontWeight: 600,
                      marginBottom: 'var(--space-1)',
                    }}>
                      {entry.keyword}
                    </div>
                    {entry.aliases && entry.aliases.length > 0 && (
                      <div style={{ display: 'flex', gap: 'var(--space-1)', flexWrap: 'wrap' }}>
                        {entry.aliases.map((alias, i) => (
                          <span
                            key={i}
                            style={{
                              padding: '1px var(--space-2)',
                              borderRadius: 'var(--radius-sm)',
                              backgroundColor: 'var(--bg-tertiary)',
                              color: 'var(--text-muted)',
                              fontSize: '10px',
                              fontFamily: 'var(--font-mono)',
                            }}
                          >
                            {alias}
                          </span>
                        ))}
                      </div>
                    )}
                  </div>
                  <div style={{ display: 'flex', gap: 'var(--space-2)', flexShrink: 0 }}>
                    <button
                      onClick={() => startEdit(entry)}
                      style={{
                        ...btnStyle,
                        padding: 'var(--space-1) var(--space-3)',
                        fontSize: 'var(--text-xs)',
                      }}
                    >
                      Edit
                    </button>
                    <button
                      onClick={() => handleDelete(entry.id)}
                      style={{
                        ...btnStyle,
                        padding: 'var(--space-1) var(--space-3)',
                        fontSize: 'var(--text-xs)',
                        color: '#ff6b6b',
                        borderColor: 'rgba(255,107,107,0.3)',
                        display: 'flex',
                        alignItems: 'center',
                        gap: 'var(--space-1)',
                      }}
                    >
                      <X size={12} /> Delete
                    </button>
                  </div>
                </div>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}

export default Watchlist;