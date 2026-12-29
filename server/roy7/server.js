import {createServer} from 'node:http'
import {initializeApp} from 'firebase-admin/app'
import {getAppCheck} from 'firebase-admin/app-check'
import {relay} from './relay.js'

const {FIREBASE_PROJECT_ID,ROY7_FIREBASE_APP_ID,ROY7_PUSH_KEY}=process.env
if (!FIREBASE_PROJECT_ID) throw Error('Set FIREBASE_PROJECT_ID')
const check=getAppCheck(initializeApp({projectId:FIREBASE_PROJECT_ID}))
const handler=relay({verify:t=>check.verifyToken(t),appId:ROY7_FIREBASE_APP_ID,key:ROY7_PUSH_KEY})
createServer({requestTimeout:15000},handler).listen(17417,'127.0.0.1')
