import {Fragment,useLayoutEffect,useRef,useState} from "react";
import {Analytics} from "./analytics.jsx";
import {createRoot} from "react-dom/client";
import {flushSync} from "react-dom";
import {Action,CitySearch,DataForm,Field,Link,LiveMapPanel,Notice,Page,Panel} from "./components.jsx";
import {createPaginationSource,PagedResults} from "./pagination.jsx";
import {recordNavigation} from "../src/main/resources/static/atlas-analytics.js";
import {catalogPayload,catalogRecord,collections,request} from "../src/main/resources/static/catalog-api.js";
import {adminColumns,adminGroups} from "../src/main/resources/static/admin-data.js";
import {cookieLabel,rememberLanguage,rememberedChoice,rememberChoice,updateCookieBanner} from "../src/main/resources/static/cookie-banner.js";
import {liveCategories,loadCasablancaPlaces,loadViewportPlaces} from "../src/main/resources/static/live-places.js";
import {cities} from "../src/main/resources/static/assets/cities.js";
import {regions} from "../src/main/resources/static/assets/borders.js";
import {paint} from "../src/main/resources/static/artwork.js";
import {modules,schemas,adminSections} from "../src/main/resources/static/data.js";
import {$,normalize,lang,t,input,searchMatch,values} from "../src/main/resources/static/ui.js";

const root=$("app");
const dialog=$("dialog");
const pageRoot=createRoot(root);
const headerRoot=createRoot($("header"));
const footerRoot=createRoot($("footer"));
const dialogRoot=createRoot($("dialog-body"));
let pageRevision=0;
let dialogRevision=0;
const pagedRoots=new Set();

function mountPagination(container,{name,key,renderRows,load}){
  const listRoot=createRoot(container);
  pagedRoots.add(listRoot);
  const source=createPaginationSource();
  listRoot.render(<PagedResults source={source} name={name} storageKey={key} renderRows={renderRows} load={load}/>);
  return {...source,dispose(){
    if(pagedRoots.delete(listRoot))listRoot.unmount();
  }};
}

// Leaflet and the existing list widgets attach to the DOM after the page is committed.
function mountPage(content){
  for(const listRoot of pagedRoots)listRoot.unmount();
  pagedRoots.clear();
  flushSync(()=>pageRoot.render(<Fragment key={++pageRevision}>{content}</Fragment>));
}
const state={records:[],user:null,guest:false};
try{sessionStorage.removeItem("atlas-frontend-preview-v1");}catch{}
document.cookie="smartcity_demo_student=; Max-Age=0; Path=/; SameSite=Lax";
const apiStatus={};
const connected=section=>Object.hasOwn(collections,section);
const keepLocal=record=>record.atlasCity;
for(const city of cities){
  state.records.push({id:"atlas-"+city.id,module:"cities",city:city.id,name:city.name,country:"Morocco",
    latitude:city.center[0],longitude:city.center[1],atlasCity:true});
}

let loadSequence=0;
let personalCvs=[];
let cvStatus="";
let favouriteStatus="";
let favourites=new Set();
let manageableJobs=new Set();
let jobEmployers=[];
const canReviewJobs=()=>Boolean(state.user?.employer||state.user?.superAdmin);
const canOpenAdmin=()=>Boolean(state.user?.admin||canReviewJobs());
async function loadCatalog(){
  const sequence=++loadSequence;
  if(view.name==="admin"&&(!canOpenAdmin()||["analytics","activity"].includes(view.params.get("tab"))))return;
  const admin=view.name==="admin";
  if(!admin||!canReviewJobs())manageableJobs.clear();
  const account=view.name==="account";
  const tab=view.params.get("tab");
  if(account&&(!canUse()||!["cv","favourites","bookings","applications"].includes(tab)))return;
  if(account&&tab==="cv"&&view.params.get("edit")==="new")return;
  const entries=Object.entries(collections).flatMap(([section,url])=>{
    if(section==="activity")return [];
    if(section==="users"||section==="students")return admin&&tab===section?[[section,url]]:[];
    if(section==="bookings"||section==="applications"){
      if(admin)return (section==="bookings"?state.user.admin:canReviewJobs())?[[section,url]]:[];
      return account&&canUse()&&tab===section?[[section,url+"/mine"]]:[];
    }
    return [[section,section==="news"&&admin&&state.user.admin?url+"/admin":url]];
  });
  if(admin&&canReviewJobs())entries.push(["manageableJobs","jobs/manage"]);
  if(admin&&state.user.admin&&tab==="jobs")entries.push(["jobEmployers","job-employers"]);
  if(canUse()&&(Object.hasOwn(modules,view.name)||view.name==="search"||(account&&tab==="favourites"))){
    entries.push(["favourites","favourites"]);
    favouriteStatus="Loading favourites…";
  }
  if(account&&tab==="cv"&&canUse()){
    entries.push(["cv","cvs/mine"]);
    cvStatus="Loading CVs…";
  }
  entries.forEach(([section])=>{apiStatus[section]="Loading records…";});
  render();
  const responses=await Promise.allSettled(entries.map(([,url])=>request(url)));
  if(sequence!==loadSequence)return;
  const records=[];
  entries.forEach(([section],index)=>{
    const result=responses[index];
    const error=result.status==="rejected"?"Could not load records. "+result.reason.message:"";
    apiStatus[section]=error;
    if(section==="manageableJobs"){
      manageableJobs=new Set(error?[]:result.value);
    }else if(section==="jobEmployers"){
      jobEmployers=error?[]:result.value;
    }else if(section==="favourites"){
      favouriteStatus=error;
      favourites=new Set(error?[]:result.value.map(item=>item.module+"-"+item.recordId));
    }else if(section==="cv"){
      cvStatus=error;
      personalCvs=error?[]:result.value;
    }else if(!error){
      for(const row of result.value){
        if((section==="bookings"&&!admin&&!row.eventId)||(section==="applications"&&!admin&&!row.sampleSubmission))continue;
        records.push(catalogRecord(section,row,records));
      }
    }
  });
  state.records=[...state.records.filter(keepLocal),...records];
  render();
}

let view;
let map;
let markers;
let disposeViewport;
let refreshViewport;
let stopCitySearch;
let formHandler;
let pending;
let travelTimer;
let walkTimer;
let preview;
let notice="";
const directoryCities=()=>[...new Map(state.records.filter(row=>row.module==="cities").map(row=>[row.city,row])).values()].map(row=>{
  const original=cities.find(city=>city.id===row.city);
  const center=Number.isFinite(row.latitude)&&Number.isFinite(row.longitude)
    ?[row.latitude,row.longitude]:original?.center;
  return {...original,id:row.city,name:row.name,center,landmark:original?.landmark||row.name};
}).filter(city=>city.center);
const cityById=key=>directoryCities().find(city=>city.id===key);
const defaultCity=()=>cityById("casablanca")||directoryCities()[0];

const inAdmin=()=>view.name==="admin";
const canUse=()=>Boolean(state.user);
const auditRows=new Map();
const byId=key=>state.records.find(record=>record.id===key)||auditRows.get(key);
function path(name,params={}){
  const query=new URLSearchParams();
  for(const [key,value] of Object.entries(params)) if(value!=null&&value!=="") query.set(key,value);
  return (name==="home"?"index":name)+".html"+(query.size?"?"+query:"");
}
function cityPath(name,params={}){
  return path(name,{city:(view?.name==="home"?preview?.id:view?.city?.id) || "casablanca",...params});
}
function readView(){
  const url=new URL(location.href);
  const filename=url.pathname.split("/").pop().replace(/\.html$/,"");
  const name=filename===""||filename==="index"?"home":filename;
  return {name,params:url.searchParams,selection:history.state?.selection??{},city:cityById(url.searchParams.get("city")) || cityById(rememberedChoice("city")) || defaultCity()};
}
function navigate(href,replace=false,selection={}){
  const url=new URL(href,location.href);
  history[replace?"replaceState":"pushState"]({selection}, "",url.pathname+url.search);
  dialog.close();
  render(true);
  recordNavigation(view.name);
  loadCatalog();
}
function selectOnClick(href,selection){
  return event=>{
    if(event.defaultPrevented||event.button!==0||event.metaKey||event.ctrlKey||event.altKey||event.shiftKey)return;
    event.preventDefault();
    notice="";
    navigate(href,false,selection);
  };
}

function SelectionLink({to,selection,children,...props}){
  return <Link to={to} onClick={selectOnClick(to,selection)} {...props}>{children}</Link>;
}

function notification(text){
  notice=text;
  render();
}
function change(language){
  rememberLanguage(language);
  document.documentElement.lang=language;
  document.documentElement.dir=language==="ar"?"rtl":"ltr";
  render();
}

function renderChrome(){
  const nav=[
    ["Home",path("home"),"home"],["City walk",cityPath("city"),"city"],
    ...Object.entries(modules).map(([key,meta])=>[meta.label,cityPath(key),key]),
    ["Account",cityPath("account"),"account"],
    ...(canReviewJobs()?[["Hiring",cityPath("admin",{tab:"applications"}),"hiring"]]:[]),
    ...(!state.user||state.user.admin?[["Administration",cityPath("admin"),"admin"]]:[])
  ];
  headerRoot.render(<>
    <Link to={path("home")} className="brand">Atlas of Morocco</Link>
    <nav aria-label={t("City modules")}>{nav.map(([title,url,name])=>
      <Link key={name} to={url} className="" data-page={name} aria-current={view.name===name?"page":undefined}>{title}</Link>
    )}</nav>
    <div className="toolbar"><Link to={cityPath("search")} className="">Search</Link>
      <label><span className="sr-only">{t("Language")}</span>
        <select id="language" value={lang()} onChange={event=>change(event.target.value)}>
          <option value="en">English</option><option value="fr">Français</option><option value="ar">العربية</option>
        </select>
      </label>
    </div>
  </>);
  footerRoot.render(<><span>{t("Atlas of Morocco")}</span><nav>
    <Link to={path("terms")} className="">Terms of Service</Link>
    <Link to={path("privacy")} className="">Privacy Policy</Link>
    <button type="button" className="cookie-settings" onClick={event=>updateCookieBanner(lang(),event.currentTarget)}>
      {cookieLabel(lang())}
    </button>
  </nav></>);
  $("dialog-close").textContent=t("Close");
  updateCookieBanner(lang());
}

function render(focus=false){
  stopCitySearch?.();
  disposeViewport?.();
  map?.remove();
  map=undefined;
  markers=undefined;
  view=readView();
  renderChrome();
  document.title=(modules[view.name]?.label || ({home:"Atlas of Morocco",city:view.city.name,account:"Account",admin:"Administration",terms:"Terms of Service",privacy:"Privacy Policy",search:"Search"}[view.name]) || "Atlas of Morocco")+" | Atlas";
  if(view.name==="home") renderHome();
  else if(view.name==="city") renderCity();
  else if(view.name==="search"||Object.hasOwn(modules,view.name)) renderCatalog();
  else if(view.name==="account") renderAccount();
  else if(view.name==="admin") renderAdmin();
  else if(["terms","privacy"].includes(view.name)) renderLegal(view.name);
  else mountPage(<Page title="Page unavailable"><Link to={path("home")}>Home</Link></Page>);
  if(focus){
    window.scrollTo(0,0);
    const heading=root.querySelector("h1");
    if(heading){heading.tabIndex=-1;heading.focus({preventScroll:true});}
  }
}
function showDialog(title,content,submit){
  formHandler=submit;
  flushSync(()=>dialogRoot.render(<Fragment key={++dialogRevision}><h2>{t(title)}</h2>{content}</Fragment>));
  if(!dialog.open) dialog.showModal();
  $("dialog-body").querySelector("input,select,textarea,button,a")?.focus();
}

function formStatus(form,text){ form.querySelector(".form-status").textContent=t(text); }

function confirmDialog(title,name,callback){
  showDialog(title,<><p>{name}</p><form data-form="dialog">
    <div className="actions"><button className="danger">{t("Delete")}</button></div>
  </form></>,()=>{
    dialog.close();
    callback();
  });
}

function accessGate(returnTo,callback,allowGuest=false){
  pending={returnTo,callback,selection:view.selection};
  showDialog(allowGuest?"Explore the city":"Sign in",<div className="stack"><div className="actions">
    <Link to={path("account",{tab:"signin",returnTo})} className="action primary">Sign in</Link>
    <Link to={path("account",{tab:"register",returnTo})}>Register</Link>
    {allowGuest&&<Action name="guest">Continue as guest</Action>}
  </div></div>);
}
function requireUser(action){
  if(canUse()){action();return;}
  accessGate(location.pathname+location.search,action);
}

function renderHome(){
  preview=cityById(preview?.id)||cityById(rememberedChoice("city"))||defaultCity();
  mountPage(<HomePage cities={directoryCities()} initialCity={preview}/>);
}

function HomePage({cities,initialCity}){
  const [city,setCity]=useState(initialCity);
  const canvas=useRef(null);
  useLayoutEffect(()=>paint(canvas.current,city),[city]);
  const showPreview=nextCity=>{
    if(!nextCity||nextCity.id===city.id)return;
    preview=nextCity;
    setCity(nextCity);
    renderChrome();
  };
  return <div className="wrap">
    <section className="hero"><div>
      <p className="eyebrow">{t("City modules")}</p>
      <h1>{t("Discover")}<br/><em>{t("Morocco.")}</em></h1>
      <p>{t("Explore landmarks, city streets and local services.")}</p>
      <label htmlFor="choose-city">{t("Choose a city")}</label>
      <div className="toolbar">
        <select id="choose-city" value={city.id} onChange={event=>{
          rememberChoice("city",event.target.value);
          showPreview(cityById(event.target.value));
        }}>
          {[...cities].sort((a,b)=>a.name.localeCompare(b.name)).map(city=><option key={city.id} value={city.id}>{city.name}</option>)}
        </select>
        <Action name="enter" className="primary">Enter city</Action>
      </div>
      <CitySearch city={city} id="atlas-search" searchPath={path("search")}/>
    </div><div className="atlas-map">
      <svg viewBox="0 0 600 500" role="img" aria-label="Morocco regional and municipal borders">
        {regions.map(([fill,d],i)=><path key={i} className="region" fill={fill} d={d}/>)}
        {regions.map(([, ,d],i)=><path key={i} className="municipal" d={d}/>)}
        <text className="sea-label" x="100" y="165" transform="rotate(-27 100 165)">Atlantic Ocean</text>
      </svg>
      {cities.map(destination=>{
        const [lat,lon]=destination.center;
        const left=(45+(lon+18)*32)/6+"%",top=(25+(36.7-lat)*28)/5+"%";
        return <button key={destination.id} className={"pin"+(destination.id===city.id?" current":"")} type="button"
          data-action="enter" data-city={destination.id} style={{left,top}} aria-label={destination.name+" · "+destination.landmark}
          onPointerEnter={()=>showPreview(destination)} onFocus={()=>showPreview(destination)}><span>{destination.name}</span></button>;
      })}
      <figure className="landmark"><canvas ref={canvas} id="landmark" width="96" height="58" aria-hidden="true"/>
        <figcaption id="landmark-caption" aria-live="polite">{city.landmark} · {city.name}</figcaption>
      </figure>
      <a className="credit" href="https://github.com/zkousama/morocco-communes" target="_blank" rel="noopener noreferrer">Boundary data</a>
    </div></section>
    <section className="chapter"><h2>{t("City modules")}</h2><nav id="home-modules">
      {Object.entries(modules).map(([key,meta])=><Link key={key} to={path(key,{city:city.id})}>{meta.label}</Link>)}
    </nav></section>
  </div>;
}

function enterCity(city){
  if(travelTimer||!city) return;
  rememberChoice("city",city.id);
  const href=path("city",{city:city.id});
  if(matchMedia("(prefers-reduced-motion: reduce)").matches){navigate(href);return;}
  $("arrival").textContent=city.name;
  $("tunnel").hidden=false;
  travelTimer=setTimeout(()=>{
    navigate(href);
    setTimeout(()=>{$("tunnel").hidden=true;travelTimer=undefined;},240);
  },440);
}

function recordsFor(key,city){
  const rows=state.records.filter(record=>record.city===city.id && record.published!==false &&
    (key==="search"?Object.hasOwn(modules,record.module)||record.module==="news":record.module===key || key==="business"&&record.module==="news"));
  return rows;
}
function getRecord(key){
  return byId(key) || recordsFor("tourism",view.city).find(record=>record.id===key);
}
function recordUrl(record){
  return path(record.module==="news"?"business":record.module,{city:record.city});
}
function ResultItems({records}){
  if(!records.length)return <p className="muted">{t("Nothing to display.")}</p>;
  return records.map(record=><article className="record" key={record.id}>
    <div><small>{t(record.category||modules[record.module]?.label||"")}</small><h3>{record.name}</h3>
      <p>{record.description||[record.venue,record.date,record.employer,record.status].filter(Boolean).join(" · ")}</p></div>
    <SelectionLink to={recordUrl(record)} selection={{record:record.id}}>Details</SelectionLink>
  </article>);
}
function CatalogFilters({records,kind}){
  const options=key=>["All",...new Set([
    ...records.map(record=>record[key]).filter(Boolean),
    ...(key==="category"?liveCategories(kind==="search"?null:kind):[])
  ])];
  const categories=options("category");
  const remembered=rememberedChoice("category");
  return <div className="filters">
    <Field descriptor={input("query","Search","search")} value={view.params.get("q")||""}/>
    <Field descriptor={input("category","Category","select",categories)}
      value={kind!=="search"&&categories.includes(remembered)?remembered:"All"}/>
    <Field descriptor={input("area","Area","select",options("area"))} value="All"/>
    {kind==="sports"&&<Field descriptor={input("date","Event date","date")}/>}
    {kind==="jobs"&&<Field descriptor={input("employment","Employment type","select",options("employment"))} value="All"/>}
    {kind==="search"&&<Field descriptor={input("module","City modules","select",[
      {value:"All",label:"All"},...Object.entries(modules).map(([value,meta])=>({value,label:meta.label}))
    ])} value="All"/>}
    <button type="submit" className="action">{t("Search")}</button>
  </div>;
}
function catalogStatus(section){
  const relevant=section==="search"?[...Object.keys(modules),"news"]:section==="business"?["business","news"]:[section];
  return [...new Set(relevant.map(key=>apiStatus[key]).filter(Boolean))].join(" ");
}
function renderCatalog(){
  const key=view.name;
  const title=modules[key]?.label || "Search";
  const selected=view.selection.record;
  const record=selected?getRecord(selected):null;
  if(selected&&record&&record.city===view.city.id&&record.published!==false&&
      (record.module===key||key==="business"&&record.module==="news"||key==="search")){
    renderRecord(record,title);return;
  }
  const records=recordsFor(key,view.city);
  mountPage(<Page title={title} description={view.city.name} back={{label:"City walk",to:cityPath("city")}}>
    <Notice>{notice}</Notice>
    <Notice>{catalogStatus(key)||(selected?"Record unavailable.":"")}</Notice>
    <form id="filters"><CatalogFilters records={records} kind={key}/></form>
    <div className="tabs">
      <Action name="show-list" id="list-toggle" aria-pressed="true">List</Action>
      <Action name="show-map" id="map-toggle" aria-pressed="false">Map</Action>
    </div>
    <p id="result-count" className="results-count" role="status"/><div id="catalog-list"/>
    {view.city.id==="casablanca"&&key!=="jobs"&&<section id="citywide" hidden>
      <h2>Across Casablanca</h2><p id="citywide-status" role="status"/><div id="citywide-results"/>
    </section>}
    <div id="catalog-map" hidden><div className="layout">
      <div className="map-shell"><div id="leaf-map" className="leaf-map"/></div><LiveMapPanel/>
    </div></div>
  </Page>);
  const filters=$("filters");
  const pager=mountPagination($("catalog-list"),{name:"Directory results",key:"directory-"+key,renderRows:records=><ResultItems records={records}/>});
  const filterRecord=(record,filters,matcher=searchMatch)=>{
    const {query,category,area,date,employment,module}=filters;
    return matcher(query,record)&&(category==="All"||record.category===category)&&(area==="All"||record.area===area)&&
      (!date||record.date===date)&&(!employment||employment==="All"||record.employment===employment)&&
      (!module||module==="All"||record.module===module||(module==="business"&&record.module==="news"));
  };
  const currentFilters=()=>Object.fromEntries(new FormData(filters));
  let results=[];
  let revision=0;
  let searchTimer;
  const recordsByKey=new Map(records.map(record=>[record.id,record]));
  const liveMatches=record=>(key==="search"||record.module===key)&&filterRecord(record,currentFilters());
  const updateCitywide=setupCitywideSearch(key,filters,currentFilters,filterRecord,()=>results);
  const update=async ()=>{
    clearTimeout(searchTimer);
    if(!filters.isConnected)return;
    const current=++revision;
    const {query,module,...criteria}=currentFilters();
    const params=new URLSearchParams({q:query,city:view.city.id,module:key==="search"?module:key,...criteria});
    const status=$("result-count");
    status.textContent=t("Loading…");
    try{
      const hits=await request("search?"+params);
      if(current!==revision||!filters.isConnected)return;
      results=hits.map(hit=>recordsByKey.get(hit.module+"-"+hit.id)).filter(Boolean);
      pager.set(results,params.toString());
      status.textContent=results.length+" "+t("Results").toLowerCase();
      if(!$("catalog-map").hidden){
        mapRows(results);
        attachViewport(()=>results,liveMatches);
        refreshViewport?.();
      }
      updateCitywide();
    }catch(error){
      if(current!==revision||!filters.isConnected)return;
      results=[];
      pager.set(results,params.toString());
      status.textContent=error.message;
      if(map&&!$("catalog-map").hidden){mapRows(results);refreshViewport?.();}
      updateCitywide();
    }
  };
  filters.onsubmit=event=>{
    event.preventDefault();
    if(!$("catalog-map").hidden&&$("citywide")) $("list-toggle").click();
    else update();
  };
  filters.oninput=event=>{
    if(event.target.name==="category")rememberChoice("category",event.target.value==="All"?null:event.target.value);
    clearTimeout(searchTimer);
    revision++;
    searchTimer=setTimeout(update,180);
  };
  $("map-toggle").onclick=()=>{
    $("catalog-map").hidden=false;
    $("catalog-list").hidden=true;
    $("map-toggle").setAttribute("aria-pressed","true");
    $("list-toggle").setAttribute("aria-pressed","false");
    mapRows(results);
    map?.invalidateSize();
    update();
  };
  $("list-toggle").onclick=()=>{
    disposeViewport?.();
    $("catalog-map").hidden=true;
    $("catalog-list").hidden=false;
    $("map-toggle").setAttribute("aria-pressed","false");
    $("list-toggle").setAttribute("aria-pressed","true");
    update();
  };
  if(view.params.get("mode")==="map") {
    $("map-toggle").click();
    const selected=getRecord(view.selection.focus);
    if(map && selected?.city===view.city.id && hasLocation(selected)) {
      map.setView([selected.latitude,selected.longitude],17);
    }
  } else update();
}
function citywideMatch(query,record){
  const text=normalize([record.name,record.aliases,record.category,record.kind,modules[record.module]?.label].join(" "));
  const equivalents={
    university:"university universite",universities:"university",universites:"university",
    ecole:"school",ecoles:"school",museum:"museum musee",musee:"museum",musees:"museum",
    cafe:"cafe",cafes:"cafe"
  };
  return normalize(query).split(/\s+/).every(word=>{
    const variants=[word,...(Object.hasOwn(equivalents,word)?equivalents[word]:"").split(" ").filter(Boolean)];
    if(word.length>4&&word.endsWith("s"))variants.push(word.slice(0,-1));
    return variants.some(term=>text.includes(term));
  });
}

function liveDetails(record){
  const {latitude,longitude}=record;
  const href="https://www.openstreetmap.org/?mlat="+latitude+"&mlon="+longitude+"#map=19/"+latitude+"/"+longitude;
  showDialog(record.name,<><p>{t(record.category)}</p><p>Source: OpenStreetMap</p>
    <a href={href} target="_blank" rel="noopener noreferrer">View on OpenStreetMap</a>
  </>);
}

function livePlaceKey(record){
  return JSON.stringify([record.name,record.category,record.latitude,record.longitude]);
}

function LiveResultItems({records}){
  if(!records.length)return <p>{t("Nothing to display.")}</p>;
  return records.map(record=><article className="record" key={livePlaceKey(record)}>
    <div><small>{t(record.category)} · OpenStreetMap</small><h3>{record.name}</h3></div>
    <button type="button" onClick={()=>liveDetails(record)}>{t("Details")}</button>
  </article>);
}

function setupCitywideSearch(key,form,currentFilters,filterRecord,getCurated){
  const section=$("citywide");
  if(!section)return ()=>{};
  const status=$("citywide-status");
  const results=$("citywide-results");
  let tileResults;
  let active;
  let timer;
  let failed=false;
  let progress="";
  let pager;
  const visible=()=>!section.hidden;

  function display(){
    if(!visible())return;

    if(!tileResults){
      results.replaceChildren();
      status.textContent=failed?"Live citywide search is unavailable. The Atlas listings above are still available.":
        progress||"Looking for places across Casablanca…";
      if(failed){
        const retry=document.createElement("button");
        retry.type="button";
        retry.textContent="Retry search";
        retry.onclick=()=>{
          failed=false;
          display();
          load();
        };
        results.append(retry);
      }
      return;
    }
    const current=currentFilters();
    const curatedNames=new Set(getCurated().map(record=>normalize(record.name)));
    const matches=tileResults.places.filter(record=>
      (key==="search"||record.module===key)&&!curatedNames.has(normalize(record.name))&&
      filterRecord(record,current,citywideMatch)
    );
    status.textContent=matches.length+" matching OpenStreetMap places."+
      (tileResults.failed?" Some parts of the city could not be loaded.":"");
    pager??=mountPagination(results,{name:"OpenStreetMap search results",key:"citywide",
      renderRows:records=><LiveResultItems records={records}/>});
    pager.set(matches,JSON.stringify(current));
  }

  async function load(){
    if(active||tileResults)return;
    const request=new AbortController();
    active=request;
    progress="";
    try{
      tileResults=await loadCasablancaPlaces(request.signal,(done,total)=>{
        progress="Looking across Casablanca ("+done+" of "+total+" map tiles)…";
        if(!request.signal.aborted&&visible())status.textContent=progress;
      });
    }catch{
      if(!request.signal.aborted)failed=true;
    }finally{
      active=undefined;
      if(!request.signal.aborted)display();
    }
  }
  form.querySelector('[name="query"]').placeholder="Search across Casablanca";
  stopCitySearch=()=>{
    clearTimeout(timer);
    active?.abort();
    stopCitySearch=undefined;
  };
  return ()=>{
    const filters=currentFilters();
    const query=normalize(filters.query);
    section.hidden=!$("catalog-map").hidden||(query.length<2&&filters.category==="All");
    clearTimeout(timer);
    if(!visible())return;
    display();
    if(!active&&!tileResults&&!failed)timer=setTimeout(load,350);
  };
}

const hasLocation=record=>Number.isFinite(record.latitude)&&Number.isFinite(record.longitude)&&
  Math.abs(record.latitude)<=90&&Math.abs(record.longitude)<=180;

function renderCity(){
  const items=recordsFor("search",view.city);
  mountPage(<Page title={view.city.name} description="City walk" back={{label:"Back to Morocco",to:path("home")}}>
    <CitySearch city={view.city} id="city-walk-search" searchPath={path("search")}/>
    <div className="tabs">{Object.entries(modules).map(([key,meta])=><Link key={key} to={cityPath(key)}>{meta.label}</Link>)}</div>
    <div className="layout"><section>
      <div className="map-shell">
        <div id="leaf-map" className="leaf-map" aria-label={t("Street map")}/>
        <div className="avatar" id="avatar" role="img" aria-label={t("Your character")}><i/><b/><span/></div>
      </div>
      <div className="map-controls"><span>{t("Walk with arrow keys or select a point on the map.")}</span>
        {[["left","←"],["up","↑"],["down","↓"],["right","→"]].map(([dir,symbol])=>
          <Action key={dir} name="walk" data-direction={dir} aria-label={"Walk "+dir}>{symbol}</Action>
        )}
      </div>
    </section><LiveMapPanel/></div>
  </Page>);
  mapRows(items,true);
  attachViewport(()=>items,()=>true);
}
function mapRows(records,walkable=false){
  const target=$("leaf-map");
  if(!window.L){target.textContent="The street map is unavailable.";return;}
  if(!map){
    map=L.map(target,{scrollWheelZoom:false,keyboard:!walkable,zoomControl:true,preferCanvas:true}).setView(view.city.center,walkable?17:16);
    L.tileLayer("https://tile.openstreetmap.org/{z}/{x}/{y}.png",{
      maxZoom:19,attribution:'&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
    }).addTo(map);
    markers=L.layerGroup().addTo(map);
    if(walkable) map.on("click",event=>walkTo(event.latlng));
  }
  markers.clearLayers();
  for(const record of records.filter(hasLocation)){
    const content=document.createElement("div");
    const title=document.createElement("strong");
    title.textContent=record.name;
    const details=document.createElement("a");
    details.href=recordUrl(record);
    details.addEventListener("click",selectOnClick(details.href,{record:record.id}));
    details.textContent=t("Details");
    content.append(title,document.createElement("br"),details);
    L.marker([record.latitude,record.longitude],{
      title:record.name,icon:L.divIcon({html:'<span class="marker"></span>',className:"",iconSize:[18,18]})
    }).addTo(markers).bindPopup(content);
  }
}
function ViewportRows({rows}){
  if(!rows.length)return <p>{t("Nothing to display.")}</p>;
  return rows.map(({record,live})=>live
    ?<LiveResultItems key={livePlaceKey(record)} records={[record]}/>
    :<ResultItems key={record.id} records={[record]}/>);
}

function attachViewport(getCurated,allowLive){
  if(disposeViewport)return;
  if(!map){
    $("viewport-status").textContent="The map is unavailable.";
    return;
  }
  const currentMap=map;
  const liveMarkers=L.layerGroup().addTo(currentMap);
  const results=$("viewport-results");
  const pager=mountPagination(results,{name:"Map places",key:"viewport",renderRows:rows=><ViewportRows rows={rows}/>});
  const status=$("viewport-status");
  let places=[];
  let controller;
  let timer;
  let disposed=false;

  const display=()=>{
    const bounds=currentMap.getBounds();
    const curated=getCurated().filter(record=>hasLocation(record)&&bounds.contains([record.latitude,record.longitude]));
    const names=new Set(curated.map(record=>normalize(record.name)));
    const visible=places.filter(record=>allowLive(record)&&!names.has(normalize(record.name)));
    pager.set([...curated.map(record=>({record,live:false})),...visible.map(record=>({record,live:true}))],
      bounds.toBBoxString());
    liveMarkers.clearLayers();
    for(const record of visible){
      const show=()=>liveDetails(record);
      L.circleMarker([record.latitude,record.longitude],{
        radius:5,weight:1,color:"#fffefa",fillColor:"#236044",fillOpacity:1
      }).addTo(liveMarkers).on("click",show);
    }
  };
  const schedule=()=>{
    clearTimeout(timer);
    controller?.abort();
    places=[];
    display();
    if(currentMap.getZoom()<15){
      status.textContent="Zoom in to see live OpenStreetMap places.";
      return;
    }
    if(view.name==="jobs"){
      status.textContent="Showing job locations in the current map area.";
      return;
    }
    status.textContent="Loading places in this area…";
    timer=setTimeout(async ()=>{
      const request=new AbortController();
      controller=request;
      try {
        const data=await loadViewportPlaces(currentMap.getBounds(),request.signal);
        if(disposed||request.signal.aborted)return;
        places=data.places;
        display();
        status.textContent=data.tooWide?"Zoom in to see live OpenStreetMap places.":
          "Showing places in the current map area. Live data: OpenStreetMap via OpenFreeMap.";
      } catch {
        if(!disposed&&!request.signal.aborted)status.textContent="Live places are unavailable. Move the map to retry.";
      }
    },350);
  };
  currentMap.on("moveend",schedule);
  currentMap.attributionControl?.addAttribution('<a href="https://openfreemap.org/">OpenFreeMap</a> · <a href="https://openmaptiles.org/">OpenMapTiles</a>');
  refreshViewport=display;
  disposeViewport=()=>{
    disposed=true;
    clearTimeout(timer);
    controller?.abort();
    currentMap.off("moveend",schedule);
    liveMarkers.remove();
    pager.dispose();
    refreshViewport=undefined;
    disposeViewport=undefined;
  };
  schedule();
}

function walkTo(target){
  if(!map || view.name!=="city") return;
  $("avatar")?.classList.add("walking");
  clearTimeout(walkTimer);
  walkTimer=setTimeout(()=>$("avatar")?.classList.remove("walking"),490);
  map.panTo(target,{animate:!matchMedia("(prefers-reduced-motion: reduce)").matches,duration:.18});
}
const vectors={left:[-26,0],right:[26,0],up:[0,-26],down:[0,26]};
function walk(direction){
  if(!map||!vectors[direction])return;
  const [x,y]=vectors[direction];
  const position=map.latLngToContainerPoint(map.getCenter());
  walkTo(map.containerPointToLatLng([position.x+x,position.y+y]));
}
function RecordDetails({record,schema=schemas[record.module]||[]}){
  return <dl>{schema.filter(({key})=>key!=="file"&&key!=="name"&&record[key]!=null&&record[key]!=="")
    .map(({key,label})=>{
      const value=record[key];
      const text=t(typeof value==="boolean"?(value?"Yes":"No"):String(value));
      return <Fragment key={key}><dt>{t(label)}</dt><dd>{key==="website"&&/^https?:\/\//i.test(value)
        ?<a href={value} target="_blank" rel="noopener noreferrer">{text}</a>:text}</dd></Fragment>;
    })}</dl>;
}
function renderRecord(record,title){
  const saved=favourites.has(record.id);
  mountPage(<Page title={record.name} description={record.category} back={{label:title,to:cityPath(view.name)}}>
    <Notice>{notice}</Notice>
    <section className="panel detail">
      <RecordDetails record={record}/>
      {record.module==="business"&&<><h2>News and announcements</h2><div id="business-news-list"/></>}
      <div className="actions">
        <Action name="favourite" data-id={record.id} disabled={favouriteStatus==="Loading favourites…"}>
          {saved?"Remove favourite":"Save favourite"}
        </Action>
        {record.module==="sports"&&record.slotId&&record.availability>0&&
          <Action name="reserve" data-id={record.id} className="primary">Reserve tickets</Action>}
        {record.module==="sports"&&!record.slotId&&<span>Reservations open after a venue slot is assigned.</span>}
        {record.module==="sports"&&record.slotId&&!record.capacity&&<span>Reservations open after capacity is confirmed.</span>}
        {record.module==="jobs"&&(record.closed
          ? <Notice>Applications are closed.</Notice>
          : <Action name="apply" data-id={record.id} className="primary">Apply</Action>)}
        {hasLocation(record)&&<SelectionLink to={cityPath(view.name,{mode:"map"})} selection={{focus:record.id}}>View on map</SelectionLink>}
      </div>
    </section>
  </Page>);
  if(record.module==="business"){
    mountPagination($("business-news-list"),{name:"Business news",key:"business-news",renderRows:records=><ResultItems records={records}/>})
      .set(state.records.filter(item=>item.module==="news"&&item.businessRef===record.id&&item.published));
  }
}

function chooseAction(action,record){
  if(!record)return;
  if(action==="favourite"){
    requireUser(()=>updateFavourite(record));
    return;
  }
  if(action==="reserve") requireUser(()=>reservation(record));
  if(action==="apply") requireUser(()=>application(record));
}
async function updateFavourite(record){
  if(!record.apiId)return;
  const saved=favourites.has(record.id);
  try{
    await request("favourites/"+record.module+"/"+record.apiId,saved?"DELETE":"PUT");
    if(saved)favourites.delete(record.id);
    else favourites.add(record.id);
    notification(saved?"Favourite removed.":"Favourite saved.");
  }catch(error){notification(error.message);}
}

async function submitWorkflow(form,operation){
  const button=form.querySelector("button");
  if(button.disabled)return;
  button.disabled=true;
  try{await operation();}
  catch(error){formStatus(form,error.message);}
  finally{button.disabled=false;}
}
function reservation(record){
  const schema=[input("quantity","Tickets","number")];
  showDialog("Reserve tickets",<><p>{record.name} · {record.availability} available · {record.price} MAD each</p>
    <DataForm schema={schema} record={{quantity:1}} submit="Reserve" required={["quantity"]}/>
  </>,form=>submitWorkflow(form,async ()=>{
      const quantity=values(form,schema).quantity;
      if(!Number.isInteger(quantity)||quantity<1)throw new Error("Enter a positive whole number of tickets.");
      await request("bookings/reservations","POST",{eventId:record.apiId,quantity});
      notice="Reservation submitted for confirmation.";
      navigate(cityPath("account",{tab:"bookings"}));
    }));
}
async function application(record){
  showDialog("Apply",<Notice>Loading CVs…</Notice>);
  const loading=$("dialog-body").firstChild;
  try{
    const available=await request("cvs/mine");
    if(!dialog.open||$("dialog-body").firstChild!==loading)return;
    if(!available.length){
      showDialog("Apply",<><p>Upload a PDF before applying.</p>
        <SelectionLink to={cityPath("account",{tab:"cv",edit:"new"})} selection={{job:record.id}} className="action primary">Upload CV</SelectionLink></>);
      return;
    }
    const schema=[input("cvId","CV","select",available.map(cv=>({value:cv.id,label:cv.title}))),input("note","Cover note","textarea")];
    showDialog("Apply",<><p>{record.name}</p>
      <DataForm schema={schema} submit="Submit application" required={["cvId"]}/>
    </>,form=>submitWorkflow(form,async ()=>{
        const {cvId,note}=values(form,schema);
        await request("job_applications/submissions","POST",{jobId:record.apiId,cvId:Number(cvId),coverNote:note});
        notice="Application submitted.";
        navigate(cityPath("account",{tab:"applications"}));
      }));
  }catch(error){
    if(dialog.open&&$("dialog-body").firstChild===loading)showDialog("Apply",<Notice>{error.message}</Notice>);
  }
}
const cvUploadFields=[input("title","CV title"),input("file","PDF","file")];
function CVDownload({id,review=false}){
  const [status,setStatus]=useState("");
  async function download(){
    setStatus("");
    try{
      const file=await request("cvs/"+encodeURIComponent(id)+(review?"/review":"/file"),"GET",undefined,{download:true});
      const name=file.headers.get("Content-Disposition")?.match(/filename="([^"]+)"/)?.[1]||"cv.pdf";
      const url=URL.createObjectURL(await file.blob());
      const link=document.createElement("a");
      link.href=url;
      link.download=name;
      link.click();
      setTimeout(()=>URL.revokeObjectURL(url),1000);
    }catch(error){setStatus(error.message);}
  }
  return <><button type="button" onClick={download}>Download CV</button>{status&&<Notice>{status}</Notice>}</>;
}
function renderPersonalAccount(tab){
  let content;
  let rows;
  let renderRows;
  const list=<div id="account-list"/>;
  const error=tab==="cv"?cvStatus:tab==="favourites"?favouriteStatus:apiStatus[tab];
  if(tab==="cv"&&view.params.get("edit")==="new"){
    content=<Panel title="Upload CV" form>
      <DataForm schema={cvUploadFields} submit="Upload" required={["title","file"]} type="personal-cv"/>
    </Panel>;
  }else if(tab==="cv"){
    rows=personalCvs;
    renderRows=items=>items.length?items.map(cv=><article className="record" key={cv.id}>
      <div><h3>{cv.title}</h3><p>{cv.filename}</p></div>
      <div className="actions"><CVDownload id={cv.id}/>
        <Action name="edit-personal-cv" data-id={cv.id}>Edit CV</Action>
        <Action name="delete-personal-cv" data-id={cv.id} className="danger">Delete CV</Action>
      </div>
    </article>):<Notice>No CVs uploaded.</Notice>;
    content=<Panel title="My CVs">
      <Link to={cityPath("account",{tab:"cv",edit:"new"})} className="action primary">Upload CV</Link>
      {error?<Notice>{error}</Notice>:list}
    </Panel>;
  }else if(tab==="favourites"){
    rows=state.records.filter(row=>favourites.has(row.id)&&row.published!==false);
    renderRows=records=><ResultItems records={records}/>;
    content=<Panel title="Favourites">{error?<Notice>{error}</Notice>:list}</Panel>;
  }else{
    rows=state.records.filter(row=>row.module===tab);
    renderRows=items=><RecordsTable rows={items}
      columns={tab==="bookings"?["name","date","status","quantity","total"]:["name","date","status","note"]}
      actions={record=>tab==="applications"?<CVDownload id={record.cvId}/>:
        record.status!=="Cancelled"&&<Action name="cancel-booking" data-id={record.id}>Cancel</Action>}/>;
    content=<Panel title={tab==="bookings"?"My bookings":"My applications"}>{error?<Notice>{error}</Notice>:list}</Panel>;
  }
  mountPage(<Page title="Account"><PersonalNav tab={tab}/><Notice>{notice}</Notice>{content}</Page>);
  if($("account-list"))mountPagination($("account-list"),{name:"Account records",key:"account-"+tab,renderRows}).set(rows);
}
async function uploadCV(form){
  await submitWorkflow(form,async ()=>{
    await request("cvs/upload","POST",new FormData(form));
    const job=view.selection.job;
    notice="CV uploaded.";
    navigate(job?cityPath("jobs"):cityPath("account",{tab:"cv"}),false,job?{record:job}:{});
  });
}
function PersonalNav({tab}){
  const links={profile:"Profile",...(state.user?.student?{cv:"My CVs"}:{}),favourites:"Favourites",
    bookings:"My bookings",applications:"My applications"};
  return <nav className="tabs">
    {Object.entries(links).map(([key,title])=><Link key={key} to={cityPath("account",{tab:key})}
      aria-current={tab===key?"page":undefined}>{title}</Link>)}
    <Action name="sign-out">Sign out</Action>
  </nav>;
}

function AccountNav(){
  return <nav className="tabs">{Object.entries({signin:"Sign in",register:"Register"}).map(([key,title])=>
    <Link key={key} to={cityPath("account",{tab:key,returnTo:view.params.get("returnTo")})}>{title}</Link>)}</nav>;
}
function accountReturn(){
  const raw=view.params.get("returnTo") || pending?.returnTo;
  if(!raw) return cityPath("account",{tab:"profile"});
  const url=new URL(raw,location.href);
  return url.origin===location.origin && /\/(city|tourism|education|sports|jobs|business|account|admin|search)\.html$/.test(url.pathname)
    ? url.pathname+url.search : cityPath("account",{tab:"profile"});
}
const profileFields=[
  input("name","Full name"),input("email","Email","email"),input("student","Student account","checkbox"),
  input("phone","Phone","tel"),input("birthday","Date of birth","date"),input("nationality","Nationality"),
  input("country","Country"),input("region","Region"),input("city","City"),input("address","Street address"),
  input("zipcode","Postal code"),input("currentPassword","Current password (required to change email)","password")
];
const passwordFields=[input("currentPassword","Current password","password"),
  input("newPassword","New password","password"),input("confirm","Confirm new password","password")];

function renderAccount(){
  const tab=view.params.get("tab")||(canUse()?"profile":"signin");
  if(tab==="forgot"||tab==="reset"){
    mountPage(<Page title="Account"><Notice>{notice}</Notice><Panel title="Reset password" form>
      {tab==="forgot"
        ? <DataForm schema={[input("email","Email","email")]} submit="Request reset code" required={["email"]} type="forgot"/>
        : <>
          <Notice>Paste the one-time code from your password reset email.</Notice>
          <DataForm schema={[input("resetCode","Reset code"),...passwordFields.slice(1)]}
            submit="Set new password" required={["resetCode","newPassword","confirm"]} type="reset"/>
          <Link to={cityPath("account",{tab:"forgot"})}>Request a new code</Link>
        </>}
      <Link to={cityPath("account",{tab:"signin"})}>Back to sign in</Link>
    </Panel></Page>);
    return;
  }
  if(canUse()&&["cv","bookings","applications","favourites"].includes(tab)){renderPersonalAccount(tab);return;}
  const credentials=[input("email","Email","email"),input("password","Password","password")];
  const registration=[input("name","Full name"),...credentials,input("confirm","Confirm password","password"),
    input("student","Student account","checkbox")];
  let content;
  if(!canUse()||tab==="signin"||tab==="register"){
    const registering=tab==="register";
    const schema=registering?registration:credentials;
    const title=registering?"Register":"Sign in";
    content=<><AccountNav/><Panel title={title} form>
      <DataForm schema={schema} submit={title} required={schema.filter(item=>item.key!=="student").map(item=>item.key)}
        type={registering?"register":"signin"}/>
      {!registering&&<Link to={cityPath("account",{tab:"forgot"})}>Forgot password?</Link>}
    </Panel></>;
  }else{
    content=<><PersonalNav tab="profile"/>
      <Panel title="Edit profile" form>
        <Notice>Turning off student status pauses CV access and new job applications. Your existing records are kept.</Notice>
        <DataForm schema={profileFields} record={state.user} submit="Save profile" required={["name","email"]} type="profile"/>
      </Panel>
      <Panel title="Change password" form>
        <Notice>Use at least 12 characters. Other sessions will be signed out.</Notice>
        <DataForm schema={passwordFields} submit="Change password" required={passwordFields.map(item=>item.key)} type="password"/>
      </Panel>
    </>;
  }
  mountPage(<Page title="Account"><Notice>{notice}</Notice>{content}</Page>);
}

function accountSubmit(form,type){
  if(type==="forgot"||type==="reset"){
    submitWorkflow(form,async ()=>{
      const data=new FormData(form);
      if(type==="forgot"){
        const result=await request("account/password-reset","POST",{email:data.get("email")});
        form.reset();
        formStatus(form,result.message);
        return;
      }
      const newPassword=data.get("newPassword");
      if(newPassword!==data.get("confirm"))throw new Error("Passwords must match.");
      await request("account/password-reset/confirm","POST",{token:data.get("resetCode").trim(),newPassword});
      state.user=null;
      notice="Password reset. Sign in with your new password.";
      navigate(cityPath("account",{tab:"signin"}),true);
    });
    return;
  }
  if(type==="profile"||type==="password"){
    submitWorkflow(form,async ()=>{
      const data=values(form,type==="profile"?profileFields:passwordFields);
      for(const key of ["currentPassword","newPassword","confirm"]){
        if(form.elements[key])data[key]=form.elements[key].value;
      }
      if(type==="password"&&data.newPassword!==data.confirm)throw new Error("Passwords must match.");
      delete data.confirm;
      if(type==="profile"&&!data.birthday)data.birthday=null;
      state.user=await request(type==="profile"?"account":"account/password","PUT",data);
      personalCvs=[];
      notification(type==="profile"?"Profile saved.":"Password changed.");
    });
    return;
  }
  if(!["register","signin"].includes(type))return;
  submitWorkflow(form,async ()=>{
    const data=Object.fromEntries(new FormData(form));
    if(type==="register"&&data.password!==data.confirm)throw new Error("Passwords must match.");
    const {name,email,password}=data;
    state.user=await request("account/"+type,"POST",{name,email,password,student:form.elements.student?.checked===true});
    const target=accountReturn();
    const continuation=pending?.callback;
    const selection=pending?.returnTo===target?pending.selection:{};
    pending=undefined;
    navigate(target,false,selection);
    if(continuation)continuation();
  });
}

const tableLabels={studentID:"Student ID",institution:"Institution",CVId:"Primary CV ID",note:"Cover note",total:"Total (MAD)",name:"Name",email:"Email",bookerName:"Booker name",bookerEmail:"Booker email",role:"Role",enabled:"Enabled",status:"Status",date:"Date",source:"Source",category:"Category",quantity:"Tickets",cv:"CV",owner:"Account",city:"City",venue:"Venue"};
function RecordsTable({rows,columns,actions}){
  if(!rows.length)return <p>{t("Nothing to display.")}</p>;
  return <div className="table-scroll"><table>
    <thead><tr>{columns.map(key=><th key={key} scope="col">{t(tableLabels[key]||key)}</th>)}
      {actions&&<th scope="col">{t("Actions")}</th>}</tr></thead>
    <tbody>{rows.map(row=><tr key={row.id}>{columns.map(key=>{
      const value=key==="city"?(cityById(row[key])?.name||row[key]):row[key];
      return <td key={key}>{t(typeof value==="boolean"?(value?"Yes":"No"):String(value??""))}</td>;
    })}{actions&&<td><div className="actions">{actions(row)}</div></td>}</tr>)}</tbody>
  </table></div>;
}

function AdminActions({tab,record}){
  const attrs={"data-id":record.id,"data-section":tab};
  if(tab==="users")return <>
    {!record.admin&&<Action name="admin-grant" {...attrs}>Grant admin access</Action>}
    {state.user.superAdmin&&<Action name="employer-grant" {...attrs}>{record.employer?"Assign employer company":"Grant employer access"}</Action>}
  </>;
  return <>
    <Action name="admin-details" {...attrs}>Details</Action>
    {tab==="bookings"?<>
      {record.status==="Pending"&&<Action name="admin-confirm-booking" {...attrs}>Confirm</Action>}
      {record.status!=="Cancelled"&&<Action name="admin-cancel-booking" className="danger" {...attrs}>Cancel</Action>}
    </>:tab==="applications"
      ?record.status==="Pending"&&<Action name="admin-edit" {...attrs}>Decide application</Action>
      :(tab!=="jobs"||manageableJobs.has(record.apiId))&&<>
        {tab==="jobs"&&<SelectionLink to={cityPath("admin",{tab:"applications"})}
          selection={{applicationJobId:record.apiId}}>View applicants</SelectionLink>}
        <Action name="admin-edit" {...attrs}>Edit</Action>
        {tab==="jobs"&&!record.closed&&<Action name="close-job" {...attrs}>Close applications</Action>}
        <Action name="admin-delete" className="danger" {...attrs}>Delete</Action>
      </>}
  </>;
}
function renderAdmin(){
  if(!canOpenAdmin()){
    mountPage(<Page title="Administration">
      <Notice>Administrator sign-in is required.</Notice>
      {!state.user&&<Link to={cityPath("account",{tab:"signin",returnTo:location.pathname+location.search})}>Sign in</Link>}
    </Page>);
    return;
  }
  const allowed=section=>section==="applications"?canReviewJobs():state.user.admin||section==="jobs";
  const requestedTab=view.params.get("tab");
  const tab=Object.hasOwn(adminSections,requestedTab)&&allowed(requestedTab)?requestedTab:state.user.admin?"overview":"jobs";
  const groups=adminGroups.map(([heading,sections])=>[heading,sections.filter(allowed)]).filter(([,sections])=>sections.length);
  const menu=<nav className="admin-nav" aria-label="Administration">{groups.map(([heading,sections])=>
    <section key={heading}><h2>{t(heading)}</h2>{sections.map(id=>
      <Link key={id} className="" to={cityPath("admin",{tab:id})} aria-current={id===tab?"page":undefined}>{adminSections[id]}</Link>
    )}</section>
  )}</nav>;
  const all=section=>state.records.filter(record=>record.module===section&&!record.atlasCity);
  const records=tab==="jobs"&&!state.user.admin?all(tab).filter(row=>manageableJobs.has(row.apiId)):all(tab);
  let body;
  if(tab==="analytics")body=<Analytics/>;
  else if(tab==="overview"){
    const metrics=[
      ["Pending bookings","bookings",all("bookings").filter(row=>row.status==="Pending").length],
      ["Applications to review","applications",all("applications").filter(row=>row.status==="Pending").length],
      ["Sport events","sports",all("sports").length]
    ].filter(([,section])=>allowed(section));
    body=<>
      <Panel title="Dashboard">
        <div className="stats">{metrics.map(([name,section,count])=>
          <Link key={section} to={cityPath("admin",{tab:section})} className=""><strong>{count}</strong>{t(name)}</Link>
        )}</div>
        <h3>Directory by module</h3><div className="actions">{Object.entries(modules).map(([section,meta])=>
          <Link key={section} to={cityPath("admin",{tab:section})}>{meta.label+" ("+all(section).length+")"}</Link>
        )}</div>
      </Panel>
      <Panel title="Recent activity"><div id="recent-activity"/>
        <Link to={cityPath("admin",{tab:"activity"})}>Activity log</Link>
      </Panel>
    </>;
  }else{
    const locked=["bookings","applications","activity","users"].includes(tab);
    const states=tab==="activity"?["INSERT","UPDATE","DELETE"]:[...new Set(records.map(row=>row.status).filter(Boolean))];
    body=<Panel title={adminSections[tab]}>
      <div className="filters">
        <Field descriptor={input("admin-query","Search","search")}/>
        {tab==="applications"&&<Field descriptor={input("application-job","Job listing","select",
          [{value:"",label:"All assigned jobs"},...all("jobs").filter(row=>manageableJobs.has(row.apiId))
            .map(row=>({value:row.apiId,label:row.name}))])} value={view.selection.applicationJobId??""}/>}
        {states.length>0&&<Field descriptor={input("admin-status","Status","select",["All",...states])} value="All"/>}
        {!locked&&<Action name="admin-add" data-section={tab} className="primary">Add</Action>}
      </div>
      {tab!=="activity"&&<p id="admin-count" className="results-count" role="status"/>}
      <div id="admin-table"/>
    </Panel>;
  }
  mountPage(<Page title={tab==="applications"||!state.user.admin?"Hiring":"Administration"}
    description={tab==="applications"?undefined:connected(tab)?"PostgreSQL directory":"Directory"}>
    {!connected(tab)&&!["overview","analytics"].includes(tab)&&<Notice>This section is unavailable.</Notice>}
    <Notice>{apiStatus[tab]}</Notice><Notice>{notice}</Notice>
    <div className="admin-layout">{menu}<div className="admin-content stack">{body}</div></div>
  </Page>);
  if(tab==="analytics")return;
  if(tab==="overview"){mountAudit($("recent-activity"),"recent-activity",false).set([]);return;}
  const search=root.querySelector('[name="admin-query"]');
  const status=root.querySelector('[name="admin-status"]');
  const jobFilter=root.querySelector('[name="application-job"]');
  if(tab==="activity"){
    const pager=mountAudit($("admin-table"),"activity-log",true);
    const update=()=>pager.set([],JSON.stringify({query:search.value.trim(),operation:status.value==="All"?"":status.value}));
    search.oninput=update;
    status.onchange=update;
    update();
    return;
  }
  const pager=mountPagination($("admin-table"),{name:"Admin records",key:"admin-"+tab,
    renderRows:rows=><RecordsTable rows={rows} columns={adminColumns[tab]}
      actions={record=><AdminActions tab={tab} record={record}/>}/>});
  const update=()=>{
    const matches=records.filter(record=>searchMatch(search.value,record)&&
      (!status||status.value==="All"||record.status===status.value)&&
      (!jobFilter?.value||String(record.jobId)===jobFilter.value));
    $("admin-count").textContent=tab==="applications"&&!matches.length&&!apiStatus[tab]
      ?"No applications match this view.":matches.length+" "+t("Results").toLowerCase();
    pager.set(matches,JSON.stringify([search.value,status?.value,jobFilter?.value]));
  };
  search.oninput=update;
  if(status)status.onchange=update;
  if(jobFilter)jobFilter.onchange=update;
  update();
}

function mountAudit(container,key,showDetails){
  auditRows.clear();
  return mountPagination(container,{
    name:showDetails?"Activity log pages":"Recent activity pages",key,
    load:async (offset,limit,filter)=>{
      const params=new URLSearchParams({offset,limit,...(filter?JSON.parse(filter):{})});
      const rows=await request(collections.activity+"?"+params);
      return rows.map(row=>catalogRecord("activity",row,[]));
    },
    renderRows:rows=>{
      auditRows.clear();
      for(const row of rows)auditRows.set(row.id,row);
      return <RecordsTable rows={rows} columns={adminColumns.activity} actions={showDetails?record=>
        <Action name="admin-details" data-id={record.id} data-section="activity">Details</Action>:undefined}/>;
    }
  });
}

const locationFields=[input("address","Address"),input("latitude","Latitude","number"),input("longitude","Longitude","number")];
const description=input("description","Description","textarea");
const nameField=input("name","Name");
const catalogFields={
  cities:[nameField,input("country","Country"),description,...locationFields.slice(1)],
  tourism:[nameField,description,input("category","Category"),...locationFields,input("hours","Opening hours"),input("rating","Rating","number")],
  education:[nameField,description,input("category","Institution type"),...locationFields,input("email","Contact email","email"),input("website","Website","url")],
  venues:[nameField,description,input("category","Venue type"),...locationFields,input("capacity","Capacity","number")],
  business:[nameField,description,input("category","Business type"),input("country","Country"),input("cityName","City"),
    input("region","Region"),...locationFields,input("email","Email","email"),input("phone","Phone"),input("tax","Tax reference"),
    input("domainName","Domain name")],
  slots:[input("start","Start time","datetime-local"),input("end","End time","datetime-local")],
  sports:[nameField,description,input("capacity","Total tickets","number"),input("price","Ticket price (MAD)","number")],
  jobs:[nameField,description,input("category","Industry"),input("employment","Employment type"),input("salary","Salary (MAD)","number"),
    input("deadline","Application deadline","date"),input("requirements","Requirements","textarea")],
  news:[nameField,input("description","Body","textarea"),input("category","Type","select",["News","Announcement"]),input("published","Published","checkbox")],
  applications:[input("status","Decision","select",[{value:"",label:"Choose a decision"},"Accepted","Rejected"])]
};
const choicesFor=(section)=>state.records.filter(row=>row.module===section&&row.apiId)
  .map(row=>({value:row.id,label:section==="slots"?row.venue+" · "+row.name:row.name}));
const refField=(key,label,section)=>input(key,label,"select",[{value:"",label:"Choose a record"},...choicesFor(section)]);
function editCatalog(section,record){
  const schema=[...catalogFields[section]];
  const place=["tourism","education","venues"].includes(section);
  if(place)schema.push(refField("cityRef","City","cities"));
  if(section==="slots")schema.push(refField("venueRef","Venue","venues"));
  if(section==="sports"){
    const usedSlots=new Set(state.records.filter(row=>row.module==="sports"&&row.id!==record?.id).map(row=>row.slotRef));
    schema.push(input("slotRef","Venue time slot","select",[{value:"",label:"Choose a slot"},
      ...choicesFor("slots").filter(choice=>!usedSlots.has(choice.value))]));
  }
  if(section==="news")schema.push(refField("businessRef","Business","business"));
  if(section==="jobs")schema.push(refField("businessRef","Business (optional)","business"));
  const chooseEmployer=section==="jobs"&&state.user.admin&&(!record||state.user.superAdmin);
  if(chooseEmployer)schema.push(input("employerId",record?"Assign employer (optional)":"Employer","select",
    [{value:"",label:"Choose an employer"},...jobEmployers.map(row=>({value:row.id,label:row.name}))]));
  const initial={cityName:view.city.name,country:"Morocco",cityRef:state.records.find(row=>row.module==="cities"&&row.apiId&&row.city===view.city.id)?.id,...record};
  if(section==="applications")initial.status="";
  const required=["name","category","country","cityRef","price","employment","salary","capacity","email","phone","cityName","start","end","status"];
  if(section==="slots")required.push("venueRef");
  if(section==="news")required.push("businessRef","description");
  if(section==="sports")required.push("slotRef");
  if(chooseEmployer&&!record&&!state.user.employer)required.push("employerId");
  if(place||section==="cities")required.push("latitude","longitude");
  showDialog(section==="applications"?"Decide application":record?"Edit":"Add",<>
    {section==="applications"&&<Notice>This decision is final.</Notice>}
    {section==="sports"&&<p>Choose a venue slot and set ticket capacity. <Link to={cityPath("admin",{tab:"slots"})}>Manage venue slots</Link></p>}
    <DataForm schema={schema} record={initial} required={required}/>
  </>,
    async form=>{
      const submit=form.querySelector('button');
      if(submit.disabled)return;
      submit.disabled=true;
      try{
        const payload=catalogPayload(section,values(form,schema));
        if(section==="applications"){
          await request("job_applications/"+record.apiId+"/status","PATCH",{status:form.elements.status.value.toUpperCase()});
        }else{
          await request(collections[section]+(record?"/"+record.apiId:""),record?"PUT":"POST",payload);
        }
        dialog.close();
        notice="Record saved.";
        await loadCatalog();
      }catch(error){formStatus(form,error.message);}
      finally{submit.disabled=false;}
    });
}

function editStudent(record){
  const institutions=choicesFor("education");
  if(record?.institutionRef&&!institutions.some(choice=>choice.value===record.institutionRef)){
    institutions.push({value:record.institutionRef,label:"Institution #"+record.educationalInstitutionId});
  }
  const schema=[
    input("studentID","Student ID","number"),
    input("institutionRef","Educational institution","select",[{value:"",label:"No institution"},...institutions]),
    input("CVId","Primary CV ID","number"),
    input("additional","Additional CV IDs (comma-separated)")
  ];
  const initial={...record,additional:record?.cvsIds.join(", ")||""};
  showDialog(record?"Edit student record":"Add student record",
    <DataForm schema={schema} record={initial} required={record?["studentID"]:["studentID","CVId"]}/>, form=>submitWorkflow(form,async ()=>{
      const row=values(form,schema);
      const positiveId=value=>Number.isSafeInteger(value)&&value>0;
      if(!positiveId(row.studentID)||(row.CVId!==null&&!positiveId(row.CVId))){
        throw new Error("Enter positive whole numbers for student and CV IDs.");
      }
      const institutionId=row.institutionRef===record?.institutionRef
        ? record.educationalInstitutionId : byId(row.institutionRef)?.apiId;
      const payload={studentID:row.studentID,educationalInstitutionId:institutionId??null};
      if(row.CVId!==null&&row.CVId!==record?.CVId)payload.CVId=row.CVId;
      if(row.additional!==initial.additional){
        const ids=row.additional?row.additional.split(",").map(item=>Number(item.trim())):[];
        if(ids.some(id=>!positiveId(id)))throw new Error("Enter comma-separated positive whole numbers for additional CV IDs.");
        payload.cvsIds=ids;
      }
      await request(collections.students+(record?"/"+record.apiId:""),record?"PUT":"POST",payload);
      dialog.close();
      notice="Student record saved.";
      await loadCatalog();
    }));
}

function adminEdit(section,record){
  if(section==="students"){
    if(inAdmin()&&state.user?.admin&&(!record||record.module===section))editStudent(record);
    return;
  }
  if(!inAdmin()||!canOpenAdmin()||!Object.hasOwn(catalogFields,section))return;
  if(record&&record.module!==section)return;
  if(section==="jobs"&&record&&!manageableJobs.has(record.apiId))return;
  if(section==="applications"&&!canReviewJobs())return;
  if(!["jobs","applications"].includes(section)&&!state.user.admin)return;
  if(section!=="applications"||record?.status==="Pending")editCatalog(section,record);
}
function renderLegal(kind){
  const privacy=kind==="privacy";
  const title=privacy?"Privacy Policy":"Terms of Service";
  mountPage(<Page title={title}><Panel title={title}>{privacy?<>
    <dl>
      <dt>Essential</dt><dd>Remembers your choices for six months.</dd>
      <dt>Language</dt><dd>Remembers your selected language for future visits. You can always change language for the current tab.</dd>
      <dt>Analytics</dt><dd>Off by default. When site analytics is enabled, your opt-in allows Atlas to count page views using a page identifier and timestamp.</dd>
      <dt>Personalization</dt><dd>Off by default. Saves your last selected city and preferred category in this browser for future visits. These preferences are stored separately from analytics.</dd>
    </dl>
    <p>Change your choices through Cookie preferences in the footer. Turning off language or personalization clears its cookies. Atlas sends no visitor details to a location provider and stores no IP addresses, ISP data, precise locations, or individual browsing history for analytics.</p>
    <p>Sign-in uses a session cookie. Account records, uploads and applications are stored on the Atlas server. Street tiles are provided by OpenStreetMap.</p>
  </>:<p>Confirm opening hours, service availability and event information with the relevant provider before making plans.</p>}</Panel></Page>);
}

function AuditValues({heading,raw}){
  const values=Object.entries(JSON.parse(raw||"{}"));
  if(!values.length)return null;
  return <><h3>{heading}</h3><dl>{values.map(([field,value])=>
    <Fragment key={field}><dt>{field}</dt><dd>{String(value??"—")}</dd></Fragment>)}</dl></>;
}

function adminAction(button,title,endpoint,operation){
  const record=byId(button.dataset.id);
  if(!inAdmin()||!state.user?.admin||!record)return;
  showDialog(title,<><p>{record.name}</p><DataForm schema={[]} submit={title}/></>,form=>submitWorkflow(form,async ()=>{
    await request(endpoint+"/"+record.apiId+"/"+operation,"POST");
    dialog.close();
    notice="Change saved.";
    await loadCatalog();
  }));
}

const actionHandlers={
  enter:button=>enterCity(cityById(button.dataset.city)||preview),
  "show-list":()=>{}, "show-map":()=>{},
  guest:()=>{
    state.guest=true;
    const target=pending?.returnTo || cityPath("city");
    pending=undefined;navigate(target);
  },
  walk:button=>walk(button.dataset.direction),
  favourite:button=>chooseAction("favourite",getRecord(button.dataset.id)),
  reserve:button=>chooseAction("reserve",getRecord(button.dataset.id)),
  apply:button=>chooseAction("apply",getRecord(button.dataset.id)),
  "sign-out":async ()=>{
    try{
      await request("account/signout","POST");
      state.user=null;state.guest=false;pending=undefined;
      favourites.clear();
      auditRows.clear();
      personalCvs=[];
      state.records=state.records.filter(keepLocal);
      navigate(path("home"));
    }catch(error){notification(error.message);}
  },
  "edit-personal-cv":button=>{
    const cv=personalCvs.find(item=>String(item.id)===button.dataset.id);
    if(!cv)return;
    showDialog("Edit CV",<DataForm schema={cvUploadFields} record={cv} required={["title"]}/>,
      form=>submitWorkflow(form,async ()=>{
        await request("cvs/mine/"+cv.id,"PUT",new FormData(form));
        dialog.close();
        notice="CV updated.";
        await loadCatalog();
      }));
  },
  "delete-personal-cv":button=>{
    const cv=personalCvs.find(item=>String(item.id)===button.dataset.id);
    if(!cv)return;
    confirmDialog("Delete CV?",cv.title,async ()=>{
      try{
        await request("cvs/mine/"+cv.id,"DELETE");
        notice="CV deleted.";
        await loadCatalog();
      }catch(error){notification(error.message);}
    });
  },
  "cancel-booking":button=>{
    const record=byId(button.dataset.id);
    if(record?.module!=="bookings")return;
    showDialog("Cancel reservation?",<><p>{record.name}</p>
      <form data-form="dialog"><button className="danger">Cancel reservation</button><p className="form-status" role="status"/></form>
    </>,
      form=>submitWorkflow(form,async ()=>{
        await request("bookings/"+record.apiId+"/cancel","POST");
        dialog.close();
        notice="Reservation cancelled.";
        await loadCatalog();
      }));
  },
  "admin-grant":button=>adminAction(button,"Grant admin access","admin-users","grant"),
  "employer-grant":button=>{
    const record=byId(button.dataset.id);
    if(!inAdmin()||!state.user?.superAdmin||record?.module!=="users")return;
    const company=refField("businessRef","Company","business");
    const title=record.employer?"Assign employer company":"Grant employer access";
    showDialog(title,<><p>{record.name}</p><DataForm schema={[company]} submit={title}
      record={{businessRef:record.employerCompanyId?"business-"+record.employerCompanyId:""}}
      required={record.employer?["businessRef"]:[]}/></>,form=>submitWorkflow(form,async ()=>{
      const companyRef=values(form,[company]).businessRef;
      await request("admin-users/"+record.apiId+"/grant-employer","POST",
        {companyId:companyRef?byId(companyRef)?.apiId:null});
      dialog.close();
      notice="Employer access saved.";
      await loadCatalog();
    }));
  },
  "admin-confirm-booking":button=>adminAction(button,"Confirm booking","bookings","admin-confirm"),
  "admin-cancel-booking":button=>adminAction(button,"Cancel booking","bookings","admin-cancel"),
  "admin-add":button=>adminEdit(button.dataset.section),
  "admin-edit":button=>adminEdit(button.dataset.section,byId(button.dataset.id)),
  "close-job":button=>{
    const record=byId(button.dataset.id);
    if(!inAdmin()||record?.module!=="jobs"||!manageableJobs.has(record.apiId))return;
    confirmDialog("Close applications?",record.name,async ()=>{
      try{
        await request("jobs/"+record.apiId+"/close","PATCH");
        notice="Applications closed.";
        await loadCatalog();
      }catch(error){notification(error.message);}
    });
  },
  "admin-details":async button=>{
    if(!inAdmin())return;
    const record=byId(button.dataset.id);
    if(record?.module==="students"){
      try{
        const row=catalogRecord("students",await request(collections.students+"/"+record.apiId),state.records);
        if(!inAdmin()||view.params.get("tab")!=="students")return;
        const items=[["Student ID",row.studentID],["Educational institution",row.institution],
          ["Primary CV ID",row.CVId],["Additional CV IDs",row.cvsIds.join(", ")]];
        showDialog(row.name,<dl>{items.map(([key,value])=><Fragment key={key}>
          <dt>{t(key)}</dt><dd>{value||"—"}</dd>
        </Fragment>)}</dl>);
      }catch(error){notification(error.message);}
      return;
    }
    if(record?.module==="activity"){
      showDialog(record.name,<>
        <p>{record.operation} · {record.date} · {record.source}</p><p>Changed fields: {record.description}</p>
        <AuditValues heading="Before" raw={record.beforeValues}/><AuditValues heading="After" raw={record.afterValues}/>
        {(record.previousStatus||record.currentStatus)&&<p>{[record.previousStatus,record.currentStatus].filter(Boolean).join(" → ")}</p>}
      </>);
      return;
    }
    if(record)showDialog(record.name,<><RecordDetails record={record}/>
      {record.module==="applications"&&record.sampleSubmission&&record.cvId&&<CVDownload id={record.cvId} review/>}
    </>);
  },
  "admin-delete":button=>{
    const record=byId(button.dataset.id);
    if(!inAdmin()||!record||!connected(record.module))return;
    if(record.module==="jobs"?!manageableJobs.has(record.apiId):!state.user?.admin)return;
    confirmDialog("Delete record?",record.name,async ()=>{
      try{
        await request(collections[record.module]+"/"+record.apiId,"DELETE");
        notice="Record deleted.";
        await loadCatalog();
      }catch(error){notification(error.message);}
    });
  }
};

document.addEventListener("click",event=>{
  const trigger=event.target.closest("[data-action]");
  if(trigger){actionHandlers[trigger.dataset.action]?.(trigger);return;}
  const anchor=event.target.closest("a[href]");
  if(!anchor||anchor.target||event.defaultPrevented||event.button!==0||event.metaKey||event.ctrlKey||event.altKey||event.shiftKey)return;
  const url=new URL(anchor.href,location.href);
  if(url.origin!==location.origin||!url.pathname.endsWith(".html"))return;
  event.preventDefault();
  notice="";
  navigate(url.href);
});
document.addEventListener("submit",event=>{
  const type=event.target.dataset.form;
  if(!type)return;
  event.preventDefault();
  if(type==="dialog"){formHandler?.(event.target);return;}
  if(type==="personal-cv"){uploadCV(event.target);return;}
  if(type==="global-search"){
    const {city,q}=Object.fromEntries(new FormData(event.target));
    navigate(path("search",{city,q:q.trim()}));
    return;
  }
  accountSubmit(event.target,type);
});
document.addEventListener("keydown",event=>{
  const key={ArrowLeft:"left",ArrowRight:"right",ArrowUp:"up",ArrowDown:"down"}[event.key];
  if(!key||view.name!=="city"||dialog.open||event.target.closest?.("input,select,textarea,button,[contenteditable]"))return;
  event.preventDefault();walk(key);
});
window.addEventListener("popstate",()=>{dialog.close();notice="";render(true);recordNavigation(view.name);loadCatalog();});
change(lang());
recordNavigation(view.name);
request("account").then(user=>{state.user=user;render();}).catch(()=>{}).finally(()=>loadCatalog());
