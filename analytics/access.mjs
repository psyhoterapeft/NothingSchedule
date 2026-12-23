import {createRemoteJWKSet,jwtVerify} from 'jose';
let issuer,keys;
export async function authorized(req,env,verify=jwtVerify){
  const domain=env.TEAM_DOMAIN?.replace(/\/$/,'');
  const token=req.headers.get('Cf-Access-Jwt-Assertion');
  if(!token || !env.POLICY_AUD || !env.OWNER_EMAIL || !/^https:\/\/[a-z0-9-]+\.cloudflareaccess\.com$/.test(domain))return false;
  try {
    if(issuer!==domain){
      keys=createRemoteJWKSet(new URL(domain+'/cdn-cgi/access/certs'));
      issuer=domain;
    }
    const {payload}=await verify(token,keys,{issuer:domain,audience:env.POLICY_AUD,algorithms:['RS256'],requiredClaims:['exp','email']});
    return typeof payload.email==='string' && payload.email.toLowerCase()===env.OWNER_EMAIL.trim().toLowerCase();
  } catch {return false}
}
