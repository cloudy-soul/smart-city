import assert from "node:assert/strict";
import {readFileSync} from "node:fs";
import {registerHooks} from "node:module";
import {test} from "node:test";
import {transformSync} from "esbuild";
import {createElement} from "react";
import {renderToStaticMarkup} from "react-dom/server";

registerHooks({
  load(url,context,next){
    if(!url.endsWith(".jsx"))return next(url,context);
    const {code}=transformSync(readFileSync(new URL(url),"utf8"),{loader:"jsx",jsx:"automatic"});
    return {format:"module",source:code,shortCircuit:true};
  }
});

globalThis.document={cookie:""};
globalThis.matchMedia=()=>({matches:true});
const {DataForm}=await import("../../../frontend/components.jsx");
const {createPaginationSource,PagedResults}=await import("../../../frontend/pagination.jsx");

test("React account form keeps the existing field names and escapes user text",()=>{
  const output=renderToStaticMarkup(createElement(DataForm,{
    schema:[{key:"name",type:"text",label:"Full name"},{key:"file",type:"file",label:"PDF"}],
    record:{name:'<img src=x onerror="alert(1)">'},
    required:["name"],
    type:"profile"
  }));
  assert.match(output,/data-form="profile"/);
  assert.match(output,/<input(?=[^>]*name="name")(?=[^>]*required="")/);
  assert.match(output,/&lt;img src=x onerror=&quot;alert\(1\)&quot;&gt;/);
  assert.doesNotMatch(output,/<img/);
  assert.match(output,/accept="\.pdf,application\/pdf"/);
});

test("React pagination uses the current result source and saved page size",()=>{
  const source=createPaginationSource();
  globalThis.sessionStorage={getItem:()=>"30"};
  source.set(Array.from({length:31},(_,i)=>"row-"+i),"active filter");
  const output=renderToStaticMarkup(createElement(PagedResults,{
    source,name:"Results",storageKey:"example",renderRows:rows=>rows.join(", ")
  }));
  assert.match(output,/row-29/);
  assert.doesNotMatch(output,/row-30/);
  assert.match(output,/value="30" selected/);
  assert.match(output,/data-page-back="" disabled/);
});
