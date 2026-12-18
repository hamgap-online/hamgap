import { test, before, after, beforeEach } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails
} from '@firebase/rules-unit-testing';
import { doc, setDoc, updateDoc, getDoc, arrayRemove, Timestamp } from 'firebase/firestore';

let env;
const OWNER = 'owner1', M1 = 'member1', M2 = 'member2', OUT = 'outsider';
const G = 'g_test';

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-hamgap',
    firestore: { rules: fs.readFileSync('firestore.rules', 'utf8'), host: '127.0.0.1', port: 8080 }
  });
});
after(async () => { await env.cleanup(); });

beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), 'chats', G), {
      memberIds: [OWNER, M1, M2], type: 'group', name: 'Hi', createdBy: OWNER
    });
  });
});

const db = (uid) => env.authenticatedContext(uid).firestore();
const msg = (uid, extra) => ({ senderId: uid, createdAt: Timestamp.now(), type: 'text', text: 'سلام', ...extra });

test('owner can rename, set description, photo and perms', async () => {
  await assertSucceeds(updateDoc(doc(db(OWNER), 'chats', G), {
    name: 'New', description: 'about', photoUrl: 'https://x/y.jpg',
    perms: { sendText: true, sendMedia: false, addUsers: true, pinMessages: true, changeInfo: false }
  }));
});

test('plain member cannot rename or change perms or photo', async () => {
  await assertFails(updateDoc(doc(db(M1), 'chats', G), { name: 'Hacked' }));
  await assertFails(updateDoc(doc(db(M1), 'chats', G), { perms: { sendText: true } }));
  await assertFails(updateDoc(doc(db(M1), 'chats', G), { photoUrl: 'https://x/y.jpg' }));
  await assertFails(updateDoc(doc(db(M1), 'chats', G), { description: 'x' }));
});

test('member can still update preview and read mark', async () => {
  await assertSucceeds(updateDoc(doc(db(M1), 'chats', G), {
    lastText: 'hi', lastSenderId: M1, updatedAt: Timestamp.now()
  }));
  await assertSucceeds(updateDoc(doc(db(M1), 'chats', G), { ['lastRead.' + M1]: Timestamp.now() }));
});

test('owner name must be 1..60 chars', async () => {
  await assertFails(updateDoc(doc(db(OWNER), 'chats', G), { name: '' }));
  await assertFails(updateDoc(doc(db(OWNER), 'chats', G), { name: 'x'.repeat(61) }));
});

test('nobody can change type or add members', async () => {
  await assertFails(updateDoc(doc(db(OWNER), 'chats', G), { type: 'direct' }));
  await assertFails(updateDoc(doc(db(OWNER), 'chats', G), { memberIds: [OWNER, M1, M2, OUT] }));
});

test('member can leave but not remove someone else; owner cannot leave', async () => {
  await assertFails(updateDoc(doc(db(M1), 'chats', G), { memberIds: [OWNER, M1] })); // removes M2
  await assertSucceeds(updateDoc(doc(db(M1), 'chats', G), { memberIds: [OWNER, M2] })); // removes self
  await assertFails(updateDoc(doc(db(OWNER), 'chats', G), { memberIds: [M1, M2] }));
});

test('perms off: member blocked, owner allowed', async () => {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await updateDoc(doc(ctx.firestore(), 'chats', G), {
      perms: { sendText: false, sendMedia: false, addUsers: true, pinMessages: true, changeInfo: false }
    });
  });
  await assertFails(setDoc(doc(db(M1), 'chats', G, 'messages', 'a'), msg(M1)));
  await assertFails(setDoc(doc(db(M1), 'chats', G, 'messages', 'b'), {
    senderId: M1, createdAt: Timestamp.now(), type: 'image', imageUrl: 'https://x/i.jpg'
  }));
  await assertSucceeds(setDoc(doc(db(OWNER), 'chats', G, 'messages', 'c'), msg(OWNER)));
});

test('media off but text on', async () => {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await updateDoc(doc(ctx.firestore(), 'chats', G), {
      perms: { sendText: true, sendMedia: false, addUsers: true, pinMessages: true, changeInfo: false }
    });
  });
  await assertSucceeds(setDoc(doc(db(M1), 'chats', G, 'messages', 'a'), msg(M1)));
  await assertFails(setDoc(doc(db(M1), 'chats', G, 'messages', 'b'), {
    senderId: M1, createdAt: Timestamp.now(), type: 'image', imageUrl: 'https://x/i.jpg'
  }));
});

test('old group without perms: everyone can send', async () => {
  await assertSucceeds(setDoc(doc(db(M1), 'chats', G, 'messages', 'a'), msg(M1)));
});

test('direct chats are unaffected', async () => {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), 'chats', 'a_b'), { memberIds: ['a', 'b'], type: 'direct' });
  });
  await assertSucceeds(setDoc(doc(db('a'), 'chats', 'a_b', 'messages', 'm'), msg('a')));
  await assertSucceeds(updateDoc(doc(db('a'), 'chats', 'a_b'), { lastText: 'x' }));
  await assertFails(setDoc(doc(db(OUT), 'chats', 'a_b', 'messages', 'z'), msg(OUT)));
});

test('outsider cannot read group', async () => {
  await assertFails(getDoc(doc(db(OUT), 'chats', G)));
});
