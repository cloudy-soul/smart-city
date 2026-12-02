import {useEffect,useState,useSyncExternalStore} from "react";
import {pageOf} from "../src/main/resources/static/pagination.js";
import {t} from "../src/main/resources/static/ui.js";

export function createPaginationSource(){
  let snapshot={rows:[],filter:undefined};
  const listeners=new Set();
  return {
    getSnapshot:()=>snapshot,
    subscribe(listener){
      listeners.add(listener);
      return ()=>listeners.delete(listener);
    },
    set(rows,filter){
      snapshot={rows,filter};
      listeners.forEach(listener=>listener());
    }
  };
}

function pageSize(key){
  try{return sessionStorage.getItem("atlas-page-size-"+key)==="30"?30:15;}
  catch{return 15;}
}

export function PagedResults({source,...props}){
  const {rows,filter}=useSyncExternalStore(source.subscribe,source.getSnapshot,source.getSnapshot);
  return <Pagination key={filter??""} rows={rows} filter={filter} {...props}/>;
}

export function Pagination({name,storageKey,rows=[],filter,load,renderRows}){
  const [size,setSize]=useState(()=>pageSize(storageKey));
  const [page,setPage]=useState(1);
  const [remote,setRemote]=useState(null);
  useEffect(()=>{
    if(!load)return;
    let active=true;
    load((page-1)*size,size+1,filter).then(items=>{
      if(active)setRemote({page,size,items});
    }).catch(error=>{
      if(active)setRemote({page,size,error:error.message});
    });
    return ()=>{active=false;};
  },[load,page,size,filter]);
  const current=remote?.page===page&&remote?.size===size?remote:null;
  const result=load?{page,rows:current?.items?.slice(0,size)??[],hasNext:(current?.items?.length??0)>size}:pageOf(rows,page,size);
  const loading=load&&!current;
  const changeSize=event=>{
    const value=Number(event.target.value);
    try{sessionStorage.setItem("atlas-page-size-"+storageKey,String(value));}catch{}
    setPage(1);
    setSize(value);
    setRemote(null);
  };
  return <>
    <div data-page-rows>{current?.error?<p role="alert">{current.error}</p>:!loading&&renderRows(result.rows)}</div>
    <nav className="pagination" aria-label={name}>
      <label>{t("Per page")} <select value={size} onChange={changeSize}><option value="15">15</option><option value="30">30</option></select></label>
      <button type="button" data-page-back="" disabled={loading||result.page===1} onClick={()=>setPage(result.page-1)}>{t("Previous")}</button>
      <span role="status" data-page-label="">{loading?t("Loading…"):!current?.error&&t("Page")+" "+result.page}</span>
      <button type="button" data-page-next="" disabled={loading||!result.hasNext} onClick={()=>setPage(result.page+1)}>{t("Next")}</button>
    </nav>
  </>;
}
