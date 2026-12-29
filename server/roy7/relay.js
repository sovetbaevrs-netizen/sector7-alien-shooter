// Only registration calls are exposed. No administration or delivery endpoints.
const actions = new Set(['config', 'register', 'refresh', 'status', 'unregister'])
const text = (s, limit) => typeof s === 'string' && s.length > 0 && s.length <= limit && !/[\s\x00-\x1f]/.test(s)

export function payload(action, input) {
  if (!actions.has(action) || input?.package_name !== 'com.orbitstrike.game' || input.app_id !== 17) return
  const data = {app_id:17,package_name:'com.orbitstrike.game'}
  if (action==='config') return {...data,known_version:0}
  if (!text(input.fcm_token,4096)) return
  data.fcm_token=input.fcm_token
  if (action==='status'||action==='unregister') return data
  if (!/^[0-9a-f-]{36}$/i.test(input.installation_id) || !text(input.app_version,32)) return
  if (action==='refresh') {
    if (!text(input.old_fcm_token,4096)) return
    data.old_fcm_token=input.old_fcm_token
  }
  return {...data, installation_id:input.installation_id, app_version:input.app_version,
    platform:'android',language:['ru','kk','en'].includes(input.language)?input.language:'en',
    ...(text(input.timezone,64)?{timezone:input.timezone}:{}),
    categories:['updates'],marketing_opt_in:false,opt_in:true}
}

export function relay({verify, appId, key, send=fetch}) {
  if (!appId || !/^[a-f0-9]{64}$/i.test(key||'')) throw Error('Missing server configuration')
  return async (req,res) => {
    const end=(code, body={ok:false})=>{
      res.writeHead(code,{'content-type':'application/json','cache-control':'no-store'})
      res.end(JSON.stringify(body))
    }
    const action=req.url.match(/^\/roy7\/push\/([a-z]+)$/)?.[1]
    if(req.method!=='POST'||!actions.has(action))return end(404)
    const token=req.headers['x-firebase-appcheck']
    if(!text(token,8192))return end(401)
    try {
      if((await verify(token)).appId!==appId)return end(403)
    } catch {return end(401)}
    let data
    try {
      const chunks=[]
      let size=0
      for await(const part of req) {
        if ((size+=part.length)>12288)return end(413)
        chunks.push(part)
      }
      data=payload(action,JSON.parse(Buffer.concat(chunks)))
    } catch {return end(400)}
    if(!data)return end(400)
    try {
      const response=await send('https://ads.24test.kz/api/v1/push/mobile/'+action,{
        method:'POST',headers:{'Content-Type':'application/json','X-App-Key':key},
        redirect:'error',signal:AbortSignal.timeout(7000),body:JSON.stringify(data)
      })
      if(!response.ok)return end(response.status)
      const body=await response.json()
      if(body.ok!==true)return end(422)
      const state=body.data??body
      return end(200,action==='status'?{ok:true,registered:state.registered===true,enabled:state.enabled===true}:{ok:true})
    } catch {return end(502)}
  }
}
