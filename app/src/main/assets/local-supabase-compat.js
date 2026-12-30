/* Local Supabase-compatible adapter backed only by Android SQLite. */
(function () {
  'use strict';
  if (!window.KKLocal) throw new Error('Android 本地数据库桥接未就绪');
  const methods = { patients: 'listPatients', appointments: 'listAppointments', treatment_records: 'listTreatments' };
  function rows(table) {
    const method = methods[table];
    if (!method) throw new Error('不支持的数据表：' + table);
    return JSON.parse(KKLocal[method]()).map(row => {
      if (table === 'treatment_records' && row.treatment == null) row.treatment = row.treatment_content || '';
      return row;
    });
  }
  class LocalQuery {
    constructor(table) { this.table=table; this.action='select'; this.filters=[]; this.orders=[]; this.payload=null; this.one=false; }
    select() { return this; }
    eq(key,value) { this.filters.push([key,value]); return this; }
    order(key,options) { this.orders.push([key,!(options && options.ascending===false)]); return this; }
    insert(value) { this.action='insert'; this.payload=value; return this; }
    update(value) { this.action='update'; this.payload=value; return this; }
    delete() { this.action='delete'; return this; }
    single() { this.one=true; return this; }
    matches(row) { return this.filters.every(([k,v]) => k==='owner_id' || String(row[k]??'')===String(v??'')); }
    execute() {
      try {
        if (this.action==='select') {
          let out=rows(this.table).filter(r=>this.matches(r));
          for(let i=this.orders.length-1;i>=0;i--){const [k,asc]=this.orders[i];out.sort((a,b)=>String(a[k]??'').localeCompare(String(b[k]??''))*(asc?1:-1));}
          return {data:this.one?(out[0]??null):out,error:null};
        }
        if (this.action==='insert') {
          const values=Array.isArray(this.payload)?this.payload:[this.payload];
          const out=values.map(v=>{
            const x={...v}; delete x.owner_id;
            if(this.table==='treatment_records'&&x.treatment!=null){x.treatment_content=x.treatment;delete x.treatment;}
            const saved=JSON.parse(KKLocal.save(this.table,JSON.stringify(x)));
            if(!saved.ok)throw new Error(saved.error||'保存失败');
            return rows(this.table).find(r=>Number(r.id)===Number(saved.id))||null;
          });
          return {data:this.one?(out[0]??null):out,error:null};
        }
        const matched=rows(this.table).filter(r=>this.matches(r));
        if(this.action==='update'){
          const out=matched.map(row=>{
            const x={...this.payload,id:row.id}; delete x.owner_id;
            if(this.table==='treatment_records'&&x.treatment!=null){x.treatment_content=x.treatment;delete x.treatment;}
            const saved=JSON.parse(KKLocal.save(this.table,JSON.stringify(x)));
            if(!saved.ok)throw new Error(saved.error||'更新失败');
            return rows(this.table).find(r=>Number(r.id)===Number(row.id))||null;
          });
          return {data:this.one?(out[0]??null):out,error:null};
        }
        if(this.action==='delete'){
          matched.forEach(row=>{const saved=JSON.parse(KKLocal.delete(this.table,Number(row.id)));if(!saved.ok)throw new Error('删除失败');});
          return {data:matched,error:null};
        }
        throw new Error('未知本地数据库操作');
      } catch(error) { return {data:null,error:{message:error.message||String(error)}}; }
    }
    then(resolve,reject) { return Promise.resolve(this.execute()).then(resolve,reject); }
  }
  window.supabase={createClient:()=>({from:table=>new LocalQuery(table),auth:{
    getUser:async()=>({data:{user:null},error:null}),
    signInWithPassword:async()=>({data:{user:null},error:{message:'账号登录暂未接入，请使用本地模式。'}}),
    signOut:async()=>({error:null})
  }})};
})();