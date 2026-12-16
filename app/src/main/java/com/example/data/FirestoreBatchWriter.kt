package com.example.data

import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.tasks.await

/**
 * Reusable Firestore batching and cursor-pagination utilities.
 *
 * - Queues set/update/delete mutations and commits them in atomic WriteBatch chunks
 *   of at most [MAX_OPS_PER_BATCH] (450, safely below Firestore's 500-op ceiling).
 * - Fetches collections in bounded cursor-paginated pages (`limit` + `startAfter`)
 *   so every query obeys Firestore's bounded-read security rules and never issues
 *   unbounded collection scans.
 */
class FirestoreBatchWriter(
    private val db: FirebaseFirestore,
    private val maxOpsPerBatch: Int = MAX_OPS_PER_BATCH
) {
    private sealed interface BatchOp {
        data class Set(val ref: DocumentReference, val data: Map<String, Any>) : BatchOp
        data class Update(val ref: DocumentReference, val data: Map<String, Any>) : BatchOp
        data class Delete(val ref: DocumentReference) : BatchOp
    }

    private val ops = mutableListOf<BatchOp>()

    val pendingCount: Int
        get() = ops.size

    fun set(ref: DocumentReference, data: Map<String, Any>) {
        ops.add(BatchOp.Set(ref, data))
    }

    fun update(ref: DocumentReference, data: Map<String, Any>) {
        ops.add(BatchOp.Update(ref, data))
    }

    fun delete(ref: DocumentReference) {
        ops.add(BatchOp.Delete(ref))
    }

    /**
     * Commits all queued mutations in chunked atomic batches and returns the number
     * of Firestore WriteBatch commits executed.
     */
    suspend fun commitAll(): Int {
        if (ops.isEmpty()) return 0
        val chunkLimit = maxOpsPerBatch.coerceIn(1, 500)
        var batchesCommitted = 0
        val snapshot = ops.toList()
        ops.clear()
        for (chunk in snapshot.chunked(chunkLimit)) {
            val batch = db.batch()
            for (op in chunk) {
                when (op) {
                    is BatchOp.Set -> batch.set(op.ref, op.data)
                    is BatchOp.Update -> batch.update(op.ref, op.data)
                    is BatchOp.Delete -> batch.delete(op.ref)
                }
            }
            batch.commit().await()
            batchesCommitted++
        }
        return batchesCommitted
    }

    companion object {
        const val MAX_OPS_PER_BATCH = 450
        const val DEFAULT_COLLECTION_PAGE_SIZE = 200L

        /**
         * Reads a collection in bounded cursor-paginated pages using `orderBy(documentId)` +
         * `limit(pageSize)` + `startAfter(lastDoc)` up to [maxTotalDocs].
         */
        suspend fun fetchCollectionPaginated(
            collection: CollectionReference,
            pageSize: Long = DEFAULT_COLLECTION_PAGE_SIZE,
            maxTotalDocs: Int = 500
        ): List<DocumentSnapshot> {
            val safePageSize = pageSize.coerceIn(1L, DEFAULT_COLLECTION_PAGE_SIZE)
            val safeMax = maxTotalDocs.coerceAtLeast(1)
            val collected = mutableListOf<DocumentSnapshot>()
            var lastCursor: DocumentSnapshot? = null

            while (collected.size < safeMax) {
                val remaining = (safeMax - collected.size).toLong().coerceAtMost(safePageSize)
                var query: Query = collection
                    .orderBy(FieldPath.documentId())
                    .limit(remaining)
                if (lastCursor != null) {
                    query = query.startAfter(lastCursor)
                }
                val snap = query.get().await()
                val docs = snap.documents
                if (docs.isEmpty()) break
                collected.addAll(docs)
                if (docs.size < remaining) break
                lastCursor = docs.last()
            }
            return collected
        }

        /**
         * Pure helper for unit-testing chunk partitioning without requiring a live Firestore instance.
         */
        fun computeBatchChunkSizes(totalOps: Int, maxOpsPerBatch: Int = MAX_OPS_PER_BATCH): List<Int> {
            if (totalOps <= 0) return emptyList()
            val limit = maxOpsPerBatch.coerceIn(1, 500)
            val fullChunks = totalOps / limit
            val remainder = totalOps % limit
            return buildList {
                repeat(fullChunks) { add(limit) }
                if (remainder > 0) add(remainder)
            }
        }
    }
}
