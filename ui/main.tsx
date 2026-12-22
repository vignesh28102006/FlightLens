import {useState,useEffect} from 'react';
import {createRoot} from 'react-dom/client';

type Session={token:string;examples:Record<string,string>;history:{input:string;query:string}[];
  model:boolean;months:{source:string;rows_loaded:number}[]};
type Row={label:string;value:number|null;flights:number};
type Answer={metric:string;group:string;rows:Row[];unit:string;definition:string;
  databaseMs:number;source:string;query:string};
const titles:Record<string,string>={ARRIVAL:'Average arrival delay',DEPARTURE:'Average departure delay',
  FLIGHTS:'Scheduled flights',CANCELLATION:'Cancellation rate',WEATHER:'Weather share of delay minutes',LATE:'Late arrival rate'};
const number=(n:number)=>n.toLocaleString('en-US',{maximumFractionDigits:2});
const prompt='Which airlines had the highest cancellation rates?';

async function api(path:string,options?:RequestInit) {
  const r=await fetch('/api/'+path,options);
  if(r.redirected) { location.assign('/login'); throw Error('Sign in again.'); }
  const result=await r.json();
  if(!r.ok)throw Error(result.message||'Unable to run query.');
  return result;
}
function Chart({answer:a}:{answer:Answer}) {
  const values=a.rows.map(row=>row.value??0);
  const lo=Math.min(0,...values),hi=Math.max(0,...values);
  const at=(n:number)=>100*(n-lo)/((hi-lo)||1);
  function download(){
    const csv=[['group','value','flights'],...a.rows.map(row=>[row.label,row.value,row.flights])]
      .map(row=>row.join(',')).join('\n');
    const link=document.createElement('a');
    link.href=URL.createObjectURL(new Blob([csv],{type:'text/csv'}));
    link.download='FlightLens-'+a.metric+'.csv';link.click();URL.revokeObjectURL(link.href);
  }
  return <section className="panel">
    <div className="line"><small>{a.source} · {a.databaseMs} ms database time</small>
      <button className="plain" onClick={download}>Export CSV ↓</button></div>
    <h2 id="title">{titles[a.metric]} by {a.group.toLowerCase()}</h2>
    <p>{a.definition}</p>
    <code id="compiled">{a.query}</code>
    {a.rows.length===0?<p>No matching records. Try a different filter.</p>:
      <div id="chart">
        <div className="row labels"><span>{a.group}</span><span>Relative value</span><span>{a.unit}</span><span>Records</span></div>
        {a.rows.map((r,i)=><div key={r.label} className="row result">
          <strong>{r.label}</strong>
          <div className="track"><div className="bar" style={{left:at(Math.min(0,values[i]))+'%',
            width:Math.abs(at(values[i])-at(0))+'%',background:values[i]<0?'#bb5b2e':'#08766e'}}/></div>
          <b>{r.value===null?'—':number(r.value)}</b><span>{number(r.flights)}</span>
        </div>)}
      </div>}
  </section>;
}
function App(){
  const [session,setSession]=useState<Session>();
  const [text,change]=useState(prompt);
  const [mode,setMode]=useState('guided');
  const [answer,setAnswer]=useState<Answer>();
  const [busy,setBusy]=useState(false);
  const [error,setError]=useState('');
  async function run(input:string,kind:string,s=session){
    if(!s||busy)return;
    setBusy(true);setError('');change(input);setMode(kind);
    try{
      const result=await api('query',{method:'POST',body:JSON.stringify({input,mode:kind}),
        headers:{'Content-Type':'application/json','X-CSRF-TOKEN':s.token}});
      setAnswer(result); setSession(await api('session'));
    }catch(e){setAnswer(undefined);setError((e as Error).message);}
    finally{setBusy(false);}
  }
  useEffect(()=>{
    async function init(){
      try{
        const s:Session=await api('session');
        if(s.months.length!==3){window.setTimeout(init,2000);return;}
        setSession(s);await run(prompt,'guided',s);
      }catch(e){setError((e as Error).message);}
    }
    void init();
  },[]);
  if(!session)return <main>{error||'Preparing three months of flight records…'}</main>;
  const examples=Object.keys(session.examples);
  return <>
    <header><nav><strong>✈ &nbsp;FlightLens</strong><small>US DOMESTIC · JAN–MAR 2024</small><a href="/logout">Sign out</a></nav></header>
    <main>
      <div className="line"><h1>Explore flight performance</h1>
        <span className="pill">{number(session.months.reduce((sum,m)=>sum+m.rows_loaded,0))} flights</span></div>
      <form onSubmit={e=>{e.preventDefault();void run(text,mode);}}>
        <select aria-label="Query mode" id="mode" disabled={busy} value={mode} onChange={e=>{
          const kind=e.target.value;setMode(kind);
          change(kind==='query'?(answer?.query||'FLIGHTS BY MONTH'):kind==='guided'?prompt:'');
        }}>
          <option value="guided">Guided questions</option>
          <option value="query">Query language</option>
          {session.model&&<option value="model">Local AI</option>}
        </select>
        {mode==='guided'?<select id="question" aria-label="Question" value={text} disabled={busy} onChange={e=>change(e.target.value)}>
          {examples.map(q=><option key={q}>{q}</option>)}</select>:
          <input id="question" aria-label="Query" maxLength={350} required value={text} disabled={busy}
            placeholder={mode==='query'?'FLIGHTS BY MONTH':'Ask about US flights in Q1 2024'} onChange={e=>change(e.target.value)}/>}
        <button id="run" disabled={busy}>{busy?'Running…':'Run analysis →'}</button>
      </form>
      {mode==='model'&&<p>Verify the interpreted query below. The model can misunderstand filters and rankings.</p>}
      {error&&<p role="alert">{error}</p>}
      <div className="layout">
        <div aria-live="polite">{answer&&<Chart answer={answer}/>}</div>
        <aside>
          <section className="panel"><small>Try a question</small>
            {examples.filter(q=>q!==text).slice(0,4).map(q=><button key={q} className="link" disabled={busy} onClick={()=>run(q,'guided')}>{q}</button>)}
          </section>
          <section className="panel"><small>Recent queries</small>
            {session.history.slice(0,5).map((h,i)=><button className="link mono" key={i} disabled={busy} onClick={()=>run(h.query,'query')}>{h.query}</button>)}
          </section>
          <details className="panel"><summary>Query reference</summary>
            <p>FLIGHTS, CANCELLATION, ARRIVAL, DEPARTURE, WEATHER or LATE followed by BY and AIRLINE, ORIGIN, DESTINATION or MONTH.</p>
            <code>DEPARTURE BY AIRLINE WHERE ORIGIN=JFK AND MONTH=2024-01 MIN 100 ASC LIMIT 5</code>
            <p>MIN sets the minimum record count. ASC ranks lowest first. LIMIT accepts 1–50.</p>
          </details>
        </aside>
      </div>
      <footer>Source · US Bureau of Transportation Statistics, Reporting Carrier On-Time Performance · Q1 2024</footer>
    </main>
  </>;
}
createRoot(document.getElementById('root')!).render(<App/>);
