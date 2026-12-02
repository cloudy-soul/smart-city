import {t} from "../src/main/resources/static/ui.js";

export function Link({to,children,className="action",...props}){
  return <a href={to} className={className} {...props}>{typeof children==="string"?t(children):children}</a>;
}

export function Action({name,children,className="",...props}){
  return <button type="button" className={className} data-action={name} {...props}>{t(children)}</button>;
}

export function Page({title,description,back,children}){
  return <div className="wrap">
    {back&&<Link to={back.to} className="back">{back.label}</Link>}
    <header className="page-head"><div><h1>{t(title)}</h1>{description&&<p>{t(description)}</p>}</div></header>
    {children}
  </div>;
}

export function Panel({title,children,form=false}){
  return <section className={"panel stack"+(form?" form-wrap":"")}><h2>{t(title)}</h2>{children}</section>;
}

export function Notice({children}){
  return children?<p className="notice">{t(children)}</p>:null;
}

export function Field({descriptor,value,required=false}){
  const {key,label,type,options}=descriptor;
  const common={name:key,required};
  let control;
  if(type==="select"){
    control=<select {...common} defaultValue={value??""}>{options.map(option=>{
      const {value:id,label:text}=typeof option==="object"?option:{value:option,label:option};
      return <option key={id} value={id}>{t(text)}</option>;
    })}</select>;
  }else if(type==="textarea"){
    control=<textarea {...common} defaultValue={value??""}/>;
  }else if(type==="checkbox"){
    control=<input {...common} type="checkbox" defaultChecked={Boolean(value)}/>;
  }else if(type==="file"){
    control=<input {...common} type="file" accept=".pdf,application/pdf"/>;
  }else{
    control=<input {...common} type={type} step={type==="number"?"any":undefined} defaultValue={value??""}/>;
  }
  return <label className={"field"+(["textarea","file"].includes(type)?" wide":"")}>{t(label)}{control}</label>;
}

export function DataForm({schema,record={},submit="Save",required=[],type="dialog"}){
  return <form data-form={type}>
    <div className="fields">{schema.map(item=><Field key={item.key} descriptor={item} value={record[item.key]}
      required={required.includes(item.key)}/>)}</div>
    <div className="actions"><button className="primary">{t(submit)}</button></div>
    <p className="form-status" role="status"/>
  </form>;
}

export function CitySearch({city,id,searchPath}){
  const title=t("Search all city modules");
  return <form data-form="global-search" className="toolbar" action={searchPath} method="get">
    <input type="hidden" name="city" value={city.id}/>
    <label className="sr-only" htmlFor={id}>{title}</label>
    <input id={id} name="q" type="search" placeholder={title}/>
    <button type="submit">{t("Search")}</button>
  </form>;
}

export function LiveMapPanel(){
  return <Panel title="Places in view">
    <p id="viewport-status" role="status">Loading the map…</p>
    <div id="viewport-results" className="viewport-results"/>
  </Panel>;
}
