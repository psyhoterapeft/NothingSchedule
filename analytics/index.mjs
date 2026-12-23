import {WorkerEntrypoint} from 'cloudflare:workers';
import {authorized} from './access.mjs';
import {collect,cleanup,report} from './metrics.mjs';
import {dashboard} from './panel.mjs';

export default class Stats extends WorkerEntrypoint {
  // RPC over a private service binding only. There is no public HTTP ingestion route.
  async record(event){await collect(this.env,event)}
  async scheduled(){await cleanup(this.env.STATS_DB)}
  async fetch(req){
    const headers={'Cache-Control':'private, no-store','X-Content-Type-Options':'nosniff',
      'Referrer-Policy':'no-referrer','Content-Security-Policy':"default-src 'none'; style-src 'unsafe-inline'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'"};
    if(req.method!=='GET'||new URL(req.url).pathname!=='/'||!await authorized(req,this.env))
      return new Response('Нет доступа',{status:403,headers});
    if(!this.env.STATS_DB || !(this.env.STATS_KEY?.length>=32))
      return new Response('Проверьте STATS_DB и STATS_KEY',{status:503,headers});
    const data=await report(this.env.STATS_DB);
    return new Response(dashboard(data,new URL(req.url).searchParams.get('days')),{headers:{...headers,'Content-Type':'text/html; charset=utf-8'}});
  }
}
