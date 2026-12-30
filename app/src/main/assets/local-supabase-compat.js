/* Local compatibility layer for the original Supabase-based UI.
 * It keeps the original page's query-chain API while routing every operation
 * to the Android SQLite bridge. No network requests or cloud auth are made.
 */
(function () {
  'use strict';
  if (!window.KKLocal) throw new Error('本地数据库桥接未就绪');

  function rows(table) {
    const method = table === 'patients' ? 'listPatients'
      : table === 'appointments' ? 'listAppointments'
      : table === 'treatment_records' ? 'listTreatments' : null;
    if (!method) throw new Error('不支持的数据表');
    const result = JSON.parse(window.KKLocal[method]());
    return result.map(row => {
      if (table === 'treatment_records' && row.treatment == null)
        row.treatment = row.treatment_content || '';
      return row;
    });
  }

  class LocalQuery {
    constructor(table) {
      this.table = table; this.action = 'select'; this.filters = [];
      this.orders = []; this.payload = null; this.singleResult = false;
    }
    select() { return this; }
    eq(key, value) { this.filters.push([key, value]); return this; }
    order(key, options) {
      this.orders.push([key, !(options && options.ascending === false)]);
      return this;
    }
    insert(value) { this.action = 'insert'; this.payload = value; return this; }
    update(value) { this.action = 'update'; this.payload = value; return this; }
    delete() { this.action = 'delete'; return this; }
    single() { this.singleResult = true; return this; }
    matches(row) {
      return this.filters.every(([key, value]) =>
        key === 'owner_id' || String(row[key] ?? '') === String(value ?? ''));
    }
    execute() {
      try {
        if (this.action === 'select') {
          let result = rows(this.table).filter(row => this.matches(row));
          for (let i = this.orders.length - 1; i >= 0; i--) {
            const [key, ascending] = this.orders[i];
            result.sort((a, b) => String(a[key] ?? '').localeCompare(String(b[key] ?? '')) * (ascending ? 1 : -1));
          }
          return { data: this.singleResult ? (result[0] || null) : result, error: null };
        }
        if (this.action === 'insert') {
          const input = Array.isArray(this.payload) ? this.payload : [this.payload];
          const saved = input.map(item => {
            const normalized = Object.assign({}, item);\n            if (this.table === 'treatment_records' && normalized.treatment != null) { normalized.treatment_content = normalized.treatment; delete normalized.treatment; }\n            const result = JSON.parse(window.KKLocal.save(this.table, JSON.stringify(normalized)));
            if (!result.ok) throw new Error(result.error || '保存失败');
            return rows(this.table).find(row => Number(row.id) === Number(result.id));
          });
          return { data: this.singleResult ? (saved[0] || null) : saved, error: null };
        }
        const matched = rows(this.table).filter(row => this.matches(row));
        if (this.action === 'update') {
          const saved = matched.map(row => {
            const patch = Object.assign({}, this.payload, { id: row.id });
            const result = JSON.parse(window.KKLocal.save(this.table, JSON.stringify(patch)));
            if (!result.ok) throw new Error(result.error || '更新失败');
            return rows(this.table).find(item => Number(item.id) === Number(row.id));
          });
          return { data: this.singleResult ? (saved[0] || null) : saved, error: null };
        }
        if (this.action === 'delete') {
          matched.forEach(row => {
            const result = JSON.parse(window.KKLocal.delete(this.table, Number(row.id)));
            if (!result.ok) throw new Error('删除失败');
          });
          return { data: matched, error: null };
        }
        throw new Error('未知本地数据库操作');
      } catch (error) { return { data: null, error: { message: error.message } }; }
    }
    then(resolve, reject) { return Promise.resolve(this.execute()).then(resolve, reject); }
  }

  window.supabase = {
    createClient: function () {
      return {
        from: table => new LocalQuery(table),
        auth: {
          getUser: async () => ({ data: { user: null }, error: null }),
          signInWithPassword: async () => ({ data: { user: null }, error: { message: '账号登录暂未接入，请使用本地模式。' } }),
          signOut: async () => ({ error: null })
        }
      };
    }
  };
})();