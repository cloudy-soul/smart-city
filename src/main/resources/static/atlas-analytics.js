import {preferences} from "./cookie-banner.js";
import {request} from "./catalog-api.js";

const pages=new Set(["home","city","search","tourism","education","sports","jobs","business","privacy","terms"]);
let lastAddress;
let collection;
const pending=new Set();

document.addEventListener("atlas-consent-change",()=>{
  if(!preferences()?.analytics)for(const controller of pending)controller.abort();
});

export async function recordNavigation(page){
  const address=location.pathname+location.search;
  if(address===lastAddress)return;
  lastAddress=address;
  if(!pages.has(page)||!preferences()?.analytics)return;
  const controller=new AbortController();
  pending.add(controller);
  try{
    collection??=fetch("/api/atlas-visits/collection",{credentials:"omit",referrerPolicy:"no-referrer"})
      .then(response=>response.ok?response.json():{enabled:false}).catch(()=>({enabled:false}));
    if(!(await collection).enabled||controller.signal.aborted||!preferences()?.analytics)return;
    await request("atlas-visits","POST",{page:page.toUpperCase()},
      {signal:controller.signal,referrerPolicy:"no-referrer"});
  }catch{
    // Optional counting must never interrupt navigation.
  }finally{
    pending.delete(controller);
  }
}
