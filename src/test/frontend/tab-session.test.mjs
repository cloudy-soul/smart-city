import assert from "node:assert/strict";
import {test} from "node:test";

test("API requests retain the tab key on reload and isolate duplicated tabs",async ()=>{
  const initialStorage=new Map();
  const held=new Set();
  globalThis.window={};
  Object.defineProperty(globalThis,"navigator",{value:{locks:{
    async request(key,options,callback){
      if(held.has(key))return callback(null);
      held.add(key);
      return callback({});
    }
  }},configurable:true});
  const useStorage=store=>{
    globalThis.sessionStorage={getItem:key=>store.get(key),setItem:(key,value)=>store.set(key,value)};
  };
  const calls=[];
  globalThis.fetch=async (url,options)=>{
    calls.push({url,headers:options.headers});
    return {ok:true,json:async ()=>({})};
  };
  const client=name=>import("../../../src/main/resources/static/catalog-api.js?"+name);
  useStorage(initialStorage);
  const first=await client("first-document");
  await first.request("account");
  const key=calls.at(-1).headers["X-Atlas-Tab"];
  assert.match(key,/^[a-f0-9]{32}$/);
  assert.equal(calls.at(-1).url,"/api/account");

  held.clear();
  const refreshed=await client("refreshed-document");
  await refreshed.request("account");
  assert.equal(calls.at(-1).headers["X-Atlas-Tab"],key);

  useStorage(new Map(initialStorage));
  const duplicate=await client("duplicated-document");
  await duplicate.request("account");
  assert.notEqual(calls.at(-1).headers["X-Atlas-Tab"],key);
});
