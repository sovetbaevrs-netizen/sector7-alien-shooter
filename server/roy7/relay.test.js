import {test} from 'node:test'
import assert from 'node:assert/strict'
import {Readable} from 'node:stream'
import {relay} from './relay.js'

const base={app_id:17,package_name:'com.orbitstrike.game',fcm_token:'test',old_fcm_token:'previous',
  installation_id:'00000000-0000-4000-a000-000000000000',app_version:'2.1.0',marketing_opt_in:true,categories:['marketing']}
async function invoke(action,{app='roy',input=base,token='allowed',status=200}={}) {
  const req=Readable.from([Buffer.from(JSON.stringify(input))])
  Object.assign(req,{url:'/roy7/push/'+action,method:'POST',headers:{'x-firebase-appcheck':token}})
  const out={calls:0}
  const fn=relay({appId:'roy',verify:async()=>({appId:app}),key:'a'.repeat(64),send:async(url,options)=>{
    out.calls++
    assert.equal(url,'https://ads.24test.kz/api/v1/push/mobile/'+action)
    assert.equal(options.redirect,'error')
    assert.equal(options.headers['X-App-Key'],'a'.repeat(64))
    out.sent=JSON.parse(options.body)
    return {ok:status===200,status,json:async()=>({ok:true,registered:true,enabled:true,ignored:'private'})}
  }})
  await fn(req,{writeHead:s=>out.code=s,end:s=>out.body=JSON.parse(s)})
  return out
}
test('updates only and no admin routes',async()=>{
  for(const action of ['config','register','refresh','status','unregister']) {
    const o=await invoke(action)
    assert.equal(o.code,200)
    assert.equal(o.calls,1)
    assert.equal(o.body.ignored,undefined)
    if(['register','refresh'].includes(action)){
      assert.deepEqual(o.sent.categories,['updates'])
      assert.equal(o.sent.marketing_opt_in,false)
    }
  }
  for(const action of ['send','../send','campaign','event','register?foo=1']) assert.equal((await invoke(action)).calls,0)
})
test('wrong app, wrong card, no attestation and upstream conflicts',async()=>{
  for(const arg of [{app:'other'},{token:''},{input:{...base,app_id:34}},{input:{...base,package_name:'wrong'}}])
    assert.equal((await invoke('register',arg)).calls,0)
  assert.equal((await invoke('refresh',{status:409})).code,409)
})
