import {useEffect,useState} from "react";
import {request} from "../src/main/resources/static/catalog-api.js";
import {Panel} from "./components.jsx";
import {Pagination} from "./pagination.jsx";

const moduleLabels={TOURISM:"Tourism",EDUCATION:"Education",SPORTS:"Sport events",JOBS:"Jobs",BUSINESS:"Business"};
const identity=value=>value;

function Counts({heading,rows,format=identity,max}){
  if(!rows.length)return <p>No views to show.</p>;
  return <table><thead><tr><th scope="col">{heading}</th><th scope="col">Page views</th></tr></thead>
    <tbody>{rows.map(({label,views})=><tr key={label}><th scope="row">{format(label)}</th><td>{views}
      {max>0&&<meter aria-label={"Page views on "+label} min="0" max={max} value={views}/>}
    </td></tr>)}</tbody></table>;
}

export function Analytics(){
  const [dates,setDates]=useState({from:"",to:""});
  const [location,setLocation]=useState("COUNTRY");
  const [query,setQuery]=useState({params:"location=COUNTRY"});
  const [report,setReport]=useState(null);
  const [error,setError]=useState("");
  useEffect(()=>{
    let active=true;
    request("atlas-visits/report?"+query.params).then(data=>{
      if(!active)return;
      setReport(data);
      setDates({from:data.from,to:data.to});
    }).catch(error=>{
      if(active)setError(error.message);
    });
    return ()=>{active=false;};
  },[query]);

  const submit=event=>{
    event.preventDefault();
    const params=new URLSearchParams({location});
    for(const [key,value] of Object.entries(dates))if(value)params.set(key,value);
    setReport(null);
    setError("");
    setQuery({params:params.toString()});
  };
  const series=report?[
    {title:"Visits by day",heading:"Date",rows:report.days,key:"days",max:Math.max(0,...report.days.map(row=>row.views))},
    {title:"Most visited modules",heading:"Module",rows:report.modules,key:"modules",format:value=>moduleLabels[value]||value},
    {title:"Approximate visitor locations",heading:"Location",rows:report.locations,key:"locations"}
  ]:[];
  return <div id="atlas-analytics"><Panel title="Analytics">
    <p>Page views from opted-in visits. Dates use UTC.</p>
    <form className="filters" aria-label="Filter analytics" onSubmit={submit}>
      {[["from","Start date"],["to","End date"]].map(([key,label])=>
        <label key={key}>{label} <input name={key} type="date" value={dates[key]}
          onChange={event=>setDates({...dates,[key]:event.target.value})}/></label>
      )}
      <label>Group locations by <select name="location" value={location} onChange={event=>setLocation(event.target.value)}>
        <option value="COUNTRY">Country</option><option value="REGION">Region</option><option value="CITY">City</option>
      </select></label>
      <button type="submit">Apply filters</button>
    </form>
    <p className="analytics-status" role="status">{error||(!report?"Loading analytics…":report.total?"":"No visits in this date range.")}</p>
    {report&&<div className="analytics-results">
      <p className="analytics-total"><strong>{report.total}</strong> total page views</p>
      {report.total>0&&<div className="analytics-grid">{series.map(({title,heading,key,rows,format,max})=>
        <section key={key}><h3>{title}</h3><Pagination name={title} storageKey={"analytics-"+key} rows={rows}
          renderRows={page=><Counts heading={heading} rows={page} format={format} max={max}/>}/></section>
      )}</div>}
    </div>}
  </Panel></div>;
}
