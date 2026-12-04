// After deploying the new rules, preview with node scripts/migrate-review-ids.mjs PROJECT.
// Add --write to move legacy reviews. Conflicting records are retained for manual review.
import { initializeApp } from 'firebase-admin/app';
import { getFirestore } from 'firebase-admin/firestore';

const [projectId, mode] = process.argv.slice(2);
if (!projectId || (mode && mode !== '--write')) throw new Error('Expected PROJECT [--write]');
const reviews = getFirestore(initializeApp({projectId})).collection('reviews');
for await (const review of reviews.stream()) {
  const {userId, academyId} = review.data();
  if (!userId || !academyId) {
    console.error('Missing identity:', review.id);
    process.exitCode = 1;
    continue;
  }
  const target = reviews.doc(userId + '_' + academyId);
  if (target.id === review.id) continue;
  await reviews.firestore.runTransaction(async tx => {
    const [current, destination] = await tx.getAll(review.ref, target);
    if (!current.exists) return;
    if (destination.exists) {
      console.error('Conflicting reviews:', review.id, target.id);
      process.exitCode = 1;
      return;
    }
    console.log(review.id, '->', target.id);
    if (mode === '--write') {
      tx.create(target, current.data());
      tx.delete(review.ref);
    }
  });
}
