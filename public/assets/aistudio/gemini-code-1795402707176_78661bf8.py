import hashlib
import heapq
import math
import random
import re
from collections import Counter
from dataclasses import dataclass, field
from typing import Dict, List, Optional, Tuple


# ==============================================================================
# UTILITAS MATEMATIKA & VEKTOR (PURE PYTHON)
# ==============================================================================

def tokenize(text: str) -> List[str]:
    return re.findall(r"[a-z0-9]+", text.lower())


def dot(a: List[float], b: List[float]) -> float:
    return sum(x * y for x, y in zip(a, b))


def vec_norm(a: List[float]) -> float:
    return math.sqrt(sum(x * x for x in a))


def cosine_sim(a: List[float], b: List[float]) -> float:
    na, nb = vec_norm(a), vec_norm(b)
    if na == 0.0 or nb == 0.0:
        return 0.0
    return dot(a, b) / (na * nb)


def softmax(logits: List[float], tau: float = 1.0) -> List[float]:
    safe_tau = max(tau, 1e-6)
    scaled = [z / safe_tau for z in logits]
    max_z = max(scaled)
    exps = [math.exp(z - max_z) for z in scaled]
    total = sum(exps)
    return [e / total for e in exps]


def mat_mul(A: List[List[float]], B: List[List[float]]) -> List[List[float]]:
    B_T = list(zip(*B))
    return [[dot(row_A, list(col_B)) for col_B in B_T] for row_A in A]


def layer_norm(vec: List[float], eps: float = 1e-5) -> List[float]:
    mean = sum(vec) / len(vec)
    var = sum((x - mean) ** 2 for x in vec) / len(vec)
    denom = math.sqrt(var + eps)
    return [(x - mean) / denom for x in vec]


def relu(vec: List[float]) -> List[float]:
    return [max(0.0, x) for x in vec]


class DeterministicEmbedder:
    """Mengubah teks menjadi vektor berdimensi tetap (d_model) secara deterministik."""

    def __init__(self, dim: int = 16):
        self.dim = dim

    def embed(self, text: str) -> List[float]:
        vec = [0.0] * self.dim
        tokens = tokenize(text)
        features = list(tokens)
        # Tambahkan char-trigram agar kata serumpun tetap memiliki kemiripan vektor
        for tok in tokens:
            if len(tok) >= 3:
                features.extend(tok[i:i + 3] for i in range(len(tok) - 2))

        for feat in features:
            digest = hashlib.md5(feat.encode("utf-8")).digest()
            idx = int.from_bytes(digest[:2], "big") % self.dim
            sign = 1.0 if (digest[2] % 2 == 0) else -1.0
            vec[idx] += sign

        n = vec_norm(vec)
        return [x / n for x in vec] if n > 0 else vec


# ==============================================================================
# MODUL 1: PENCARIAN HIBRIDA (HNSW + BM25 + RECIPROCAL RANK FUSION)
# ==============================================================================

class SimpleHNSW:
    """Implementasi graf berlapis Hierarchical Navigable Small World (O(log N))."""

    def __init__(self, m: int = 4, ef_construction: int = 16, seed: int = 42):
        self.m = m
        self.ef_construction = ef_construction
        self.m_l = 1.0 / math.log(max(m, 2))
        self.rng = random.Random(seed)
        self.vectors: Dict[str, List[float]] = {}
        self.layers: List[Dict[str, set]] = []
        self.entry_point: Optional[str] = None
        self.max_layer: int = -1

    def _search_layer(
        self, query_vec: List[float], entry_id: str, ef: int, layer: int
    ) -> List[Tuple[float, str]]:
        visited = {entry_id}
        entry_sim = cosine_sim(query_vec, self.vectors[entry_id])
        # candidates: max-heap simulasi via nilai negatif; results: min-heap ukuran ef
        candidates: List[Tuple[float, str]] = [(-entry_sim, entry_id)]
        results: List[Tuple[float, str]] = [(entry_sim, entry_id)]

        while candidates:
            neg_sim, curr = heapq.heappop(candidates)
            curr_sim = -neg_sim
            if curr_sim < results[0][0] and len(results) >= ef:
                break

            for nb in self.layers[layer].get(curr, ()):
                if nb not in visited:
                    visited.add(nb)
                    nb_sim = cosine_sim(query_vec, self.vectors[nb])
                    if len(results) < ef or nb_sim > results[0][0]:
                        heapq.heappush(candidates, (-nb_sim, nb))
                        heapq.heappush(results, (nb_sim, nb))
                        if len(results) > ef:
                            heapq.heappop(results)

        return sorted(results, key=lambda x: x[0], reverse=True)

    def add(self, doc_id: str, vec: List[float]) -> None:
        self.vectors[doc_id] = vec
        lvl = int(-math.log(max(self.rng.random(), 1e-9)) * self.m_l)

        while len(self.layers) <= lvl:
            self.layers.append({})
        for l in range(lvl + 1):
            self.layers[l].setdefault(doc_id, set())

        if self.entry_point is None:
            self.entry_point = doc_id
            self.max_layer = lvl
            return

        curr = self.entry_point
        # Fase 1: Greedy descent dari lapisan tertinggi ke lvl + 1
        for l in range(self.max_layer, lvl, -1):
            res = self._search_layer(vec, curr, ef=1, layer=l)
            curr = res[0][1]

        # Fase 2: Hubungkan tetangga terdekat dari min(lvl, max_layer) ke lapisan 0
        for l in range(min(lvl, self.max_layer), -1, -1):
            candidates = self._search_layer(vec, curr, ef=self.ef_construction, layer=l)
            neighbors = [nid for _, nid in candidates[:self.m] if nid != doc_id]
            for nb in neighbors:
                self.layers[l][doc_id].add(nb)
                self.layers[l][nb].add(doc_id)
                if len(self.layers[l][nb]) > self.m * 2:
                    pruned = sorted(
                        self.layers[l][nb],
                        key=lambda x: cosine_sim(self.vectors[nb], self.vectors[x]),
                        reverse=True,
                    )[: self.m * 2]
                    self.layers[l][nb] = set(pruned)
            if candidates:
                curr = candidates[0][1]

        if lvl > self.max_layer:
            self.entry_point = doc_id
            self.max_layer = lvl

    def search(self, query_vec: List[float], top_k: int = 4, ef: int = 16) -> List[Tuple[str, float]]:
        if self.entry_point is None:
            return []
        curr = self.entry_point
        for l in range(self.max_layer, 0, -1):
            res = self._search_layer(query_vec, curr, ef=1, layer=l)
            curr = res[0][1]
        res_layer0 = self._search_layer(query_vec, curr, ef=max(ef, top_k), layer=0)
        return [(doc_id, sim) for doc_id, sim in [(nid, s) for s, nid in res_layer0[:top_k]]]


class BM25Index:
    """Pencarian leksikal presisi kata kunci (Sparse Retrieval)."""

    def __init__(self, k1: float = 1.5, b: float = 0.75):
        self.k1 = k1
        self.b = b
        self.tf: Dict[str, Counter] = {}
        self.doc_lens: Dict[str, int] = {}
        self.doc_freqs: Counter = Counter()
        self.avgdl: float = 0.0

    def build(self, docs: Dict[str, str]) -> None:
        for doc_id, text in docs.items():
            tokens = tokenize(text)
            self.tf[doc_id] = Counter(tokens)
            self.doc_lens[doc_id] = len(tokens)
            for term in set(tokens):
                self.doc_freqs[term] += 1
        self.avgdl = sum(self.doc_lens.values()) / max(len(docs), 1)

    def search(self, query: str, top_k: int = 4) -> List[Tuple[str, float]]:
        q_tokens = tokenize(query)
        n_docs = len(self.tf)
        scores: Dict[str, float] = {}

        for doc_id, freqs in self.tf.items():
            dl = self.doc_lens[doc_id]
            score = 0.0
            for term in q_tokens:
                if term not in freqs:
                    continue
                df = self.doc_freqs[term]
                idf = math.log((n_docs - df + 0.5) / (df + 0.5) + 1.0)
                f = freqs[term]
                denom = f + self.k1 * (1.0 - self.b + self.b * (dl / max(self.avgdl, 1e-9)))
                score += idf * (f * (self.k1 + 1.0)) / denom
            scores[doc_id] = score

        ranked = sorted(scores.items(), key=lambda x: x[1], reverse=True)
        return ranked[:top_k]


class HybridRetriever:
    """Menggabungkan HNSW (Dense) + BM25 (Sparse) menggunakan rumus RRF."""

    def __init__(self, embedder: DeterministicEmbedder, k_rrf: int = 60):
        self.embedder = embedder
        self.k_rrf = k_rrf
        self.hnsw = SimpleHNSW(m=4, ef_construction=16)
        self.bm25 = BM25Index()
        self.docs: Dict[str, str] = {}

    def index(self, docs: Dict[str, str]) -> None:
        self.docs = docs
        self.bm25.build(docs)
        for doc_id, text in docs.items():
            self.hnsw.add(doc_id, self.embedder.embed(text))

    def search(self, query: str, top_k: int = 3) -> List[Tuple[str, float, str]]:
        q_vec = self.embedder.embed(query)
        dense_res = self.hnsw.search(q_vec, top_k=len(self.docs))
        sparse_res = self.bm25.search(query, top_k=len(self.docs))

        rrf_scores: Dict[str, float] = {}
        for rank_list in (dense_res, sparse_res):
            for rank, (doc_id, _) in enumerate(rank_list, start=1):
                rrf_scores[doc_id] = rrf_scores.get(doc_id, 0.0) + 1.0 / (self.k_rrf + rank)

        fused = sorted(rrf_scores.items(), key=lambda x: x[1], reverse=True)[:top_k]
        return [(doc_id, score, self.docs[doc_id]) for doc_id, score in fused]


# ==============================================================================
# MODUL 2: PERHITUNGAN INTI (SCALED DOT-PRODUCT ATTENTION + SPARSE MoE)
# ==============================================================================

class AttentionMoEBlock:
    """Blok perhitungan kontekstual dengan Self-Attention dan Top-k Sparse MoE."""

    def __init__(
        self, d_model: int = 16, d_hidden: int = 24, num_experts: int = 4, top_k: int = 2, seed: int = 7
    ):
        self.d_model = d_model
        self.num_experts = num_experts
        self.top_k = top_k
        rng = random.Random(seed)

        def rand_mat(rows: int, cols: int) -> List[List[float]]:
            scale = 1.0 / math.sqrt(rows)
            return [[rng.uniform(-scale, scale) for _ in range(cols)] for _ in range(rows)]

        self.W_q = rand_mat(d_model, d_model)
        self.W_k = rand_mat(d_model, d_model)
        self.W_v = rand_mat(d_model, d_model)
        self.W_router = rand_mat(d_model, num_experts)
        self.experts = [(rand_mat(d_model, d_hidden), rand_mat(d_hidden, d_model)) for _ in range(num_experts)]

    def _expert_forward(self, expert_idx: int, x: List[float]) -> List[float]:
        W1, W2 = self.experts[expert_idx]
        hidden = relu(mat_mul([x], W1)[0])
        return mat_mul([hidden], W2)[0]

    def forward(self, X: List[List[float]]) -> Tuple[List[List[float]], List[List[float]], Counter]:
        # 1. Scaled Dot-Product Self-Attention: softmax(QK^T / sqrt(d_k)) V
        Q = mat_mul(X, self.W_q)
        K = mat_mul(X, self.W_k)
        V = mat_mul(X, self.W_v)

        scale = math.sqrt(self.d_model)
        attn_weights = [
            softmax([dot(q_row, k_row) / scale for k_row in K])
            for q_row in Q
        ]
        attn_out = mat_mul(attn_weights, V)
        H = [layer_norm([x + a for x, a in zip(x_row, a_row)]) for x_row, a_row in zip(X, attn_out)]

        # 2. Sparse Mixture-of-Experts (aktifkan hanya Top-k expert per token)
        outputs: List[List[float]] = []
        expert_usage: Counter = Counter()

        for h in H:
            router_logits = mat_mul([h], self.W_router)[0]
            top_indices = sorted(
                range(self.num_experts), key=lambda idx: router_logits[idx], reverse=True
            )[: self.top_k]
            gate_weights = softmax([router_logits[i] for i in top_indices])

            moe_vec = [0.0] * self.d_model
            for idx, weight in zip(top_indices, gate_weights):
                expert_usage[f"Expert-{idx}"] += 1
                exp_out = self._expert_forward(idx, h)
                moe_vec = [m + weight * e for m, e in zip(moe_vec, exp_out)]

            outputs.append(layer_norm([h_val + m_val for h_val, m_val in zip(h, moe_vec)]))

        return outputs, attn_weights, expert_usage


# ==============================================================================
# MODUL 3: PENELUSURAN PENALARAN (MCTS-PUCT + PROCESS REWARD MODEL)
# ==============================================================================

@dataclass
class ReasoningNode:
    step_text: str
    depth: int
    prior_p: float
    doc_ref: Optional[str] = None
    doc_rrf: float = 0.0
    parent: Optional["ReasoningNode"] = None
    children: List["ReasoningNode"] = field(default_factory=list)
    visits_n: int = 0
    total_value_w: float = 0.0

    @property
    def q_value(self) -> float:
        return self.total_value_w / self.visits_n if self.visits_n > 0 else 0.0


class MCTSReasoningEngine:
    """Menelusuri pohon hipotesis dengan PUCT dan memverifikasi tiap langkah via PRM."""

    def __init__(self, embedder: DeterministicEmbedder, c_puct: float = 1.4, max_depth: int = 3):
        self.embedder = embedder
        self.c_puct = c_puct
        self.max_depth = max_depth

    def _puct_score(self, parent: ReasoningNode, child: ReasoningNode) -> float:
        exploration = self.c_puct * child.prior_p * math.sqrt(max(parent.visits_n, 1)) / (1 + child.visits_n)
        return child.q_value + exploration

    def _expand(
        self,
        node: ReasoningNode,
        context_vec: List[float],
        retrieved_docs: List[Tuple[str, float, str]],
    ) -> None:
        proposals: List[Tuple[str, Optional[str], float]] = []

        if node.depth == 0:
            # Kedalaman 1: Pilih sudut pandang analisis
            proposals = [
                ("Fokus pada efisiensi komputasi dan arsitektur memori hibrida", None, 0.0),
                ("Fokus pada presisi pencarian data dan penggabungan peringkat", None, 0.0),
                ("Fokus pada verifikasi penalaran bertahap saat inferensi", None, 0.0),
            ]
        elif node.depth == 1:
            # Kedalaman 2: Kaitkan dengan bukti dokumen hasil HNSW+RRF
            for doc_id, rrf_score, doc_text in retrieved_docs:
                proposals.append((f"Verifikasi bukti [{doc_id}]: {doc_text}", doc_id, rrf_score))
        elif node.depth == 2:
            # Kedalaman 3: Rumuskan sintesis keputusan
            proposals = [
                ("Kesimpulan: Gabungkan retrieval hibrida dengan verifikasi bertahap agar akurat dan cepat", node.doc_ref, node.doc_rrf),
                ("Kesimpulan: Prioritaskan penghematan memori jangka panjang melalui aktivasi selektif", node.doc_ref, node.doc_rrf),
            ]

        # Hitung prior P(s, a) berdasarkan kesesuaian dengan vektor Attention-MoE
        raw_logits = [
            cosine_sim(context_vec, self.embedder.embed(text)) * 3.0 + (rrf * 15.0)
            for text, _, rrf in proposals
        ]
        priors = softmax(raw_logits)

        for (text, doc_ref, rrf), p in zip(proposals, priors):
            node.children.append(
                ReasoningNode(
                    step_text=text,
                    depth=node.depth + 1,
                    prior_p=p,
                    doc_ref=doc_ref,
                    doc_rrf=rrf,
                    parent=node,
                )
            )

    def _prm_evaluate(self, leaf: ReasoningNode, context_vec: List[float]) -> float:
        """Process Reward Model: V(s_t) = produk probabilitas validitas setiap langkah."""
        path: List[ReasoningNode] = []
        curr: Optional[ReasoningNode] = leaf
        while curr is not None and curr.depth > 0:
            path.append(curr)
            curr = curr.parent
        path.reverse()

        cumulative_validity = 1.0
        for step in path:
            sem_align = (cosine_sim(context_vec, self.embedder.embed(step.step_text)) + 1.0) / 2.0
            evidence_bonus = min(step.doc_rrf * 8.0, 0.25)
            step_prob = min(0.98, max(0.35, 0.55 * sem_align + 0.30 * step.prior_p + evidence_bonus + 0.20))
            cumulative_validity *= step_prob

        return cumulative_validity

    def search(
        self,
        query: str,
        context_vec: List[float],
        retrieved_docs: List[Tuple[str, float, str]],
        budget: int = 24,
    ) -> Tuple[List[ReasoningNode], float]:
        root = ReasoningNode(step_text=f"Masalah: {query}", depth=0, prior_p=1.0)

        for _ in range(budget):
            node = root
            # 1. Selection (PUCT)
            while node.children and node.depth < self.max_depth:
                node = max(node.children, key=lambda c: self._puct_score(node, c))

            # 2. Expansion
            if node.depth < self.max_depth:
                self._expand(node, context_vec, retrieved_docs)
                if node.children:
                    node = max(node.children, key=lambda c: c.prior_p)

            # 3. Evaluation (PRM)
            reward = self._prm_evaluate(node, context_vec)

            # 4. Backpropagation
            curr: Optional[ReasoningNode] = node
            while curr is not None:
                curr.visits_n += 1
                curr.total_value_w += reward
                curr = curr.parent

        # Ekstrak jalur terbaik berdasarkan kombinasi kunjungan (N) dan nilai rata-rata (Q)
        best_path = [root]
        curr = root
        while curr.children:
            curr = max(curr.children, key=lambda c: (c.visits_n, c.q_value))
            best_path.append(curr)

        return best_path, best_path[-1].q_value


# ==============================================================================
# MODUL 4: PENDESKRIPSIAN (CROSS-ATTENTION + TEMPERATURE TOP-p SAMPLING)
# ==============================================================================

class NucleusTextSynthesizer:
    """Menyusun deskripsi analitis dengan Cross-Attention, Temperature, dan Top-p."""

    def __init__(self, embedder: DeterministicEmbedder, seed: int = 2026):
        self.embedder = embedder
        self.rng = random.Random(seed)
        self.phrase_bank: List[List[str]] = [
            # Slot 0: Pembuka tesis
            [
                "Berdasarkan hasil analisis terverifikasi, arsitektur AI paling tangguh menggabungkan pencarian hibrida dan penalaran bertahap.",
                "Hasil penelusuran menunjukkan bahwa efisiensi komputasi modern bertumpu pada aktivasi selektif dan memori konteks panjang.",
                "Evaluasi sistem menegaskan bahwa keakuratan jawaban meningkat tajam saat pencarian semantik dipadukan dengan verifikasi proses.",
            ],
            # Slot 1: Mekanisme teknis
            [
                "Tahap pencarian HNSW dan BM25 yang disatukan lewat RRF berhasil menyaring bukti paling relevan dalam waktu logaritmik.",
                "Blok Attention dan Sparse MoE memfokuskan komputasi hanya pada pakar yang sesuai sehingga latensi tetap rendah.",
                "Penelusuran MCTS berbasis PUCT mengevaluasi berbagai cabang hipotesis sebelum mengunci jalur logika terbaik.",
            ],
            # Slot 2: Rekomendasi akhir
            [
                "Sebagai langkah implementasi, terapkan verifikasi PRM pada tugas analitis berat dan atur temperature rendah agar narasi tetap presisi.",
                "Untuk produksi skala besar, kombinasikan indeks vektor hibrida dengan alokasi komputasi adaptif sesuai tingkat kerumitan kueri.",
                "Dengan menyeimbangkan eksplorasi pohon logika dan seleksi nucleus Top-p, sistem menghasilkan penjelasan yang tajam sekaligus grounded.",
            ],
        ]

    def _cross_attend(self, query_state: List[float], memory_matrix: List[List[float]]) -> List[float]:
        scale = math.sqrt(len(query_state))
        weights = softmax([dot(query_state, mem_vec) / scale for mem_vec in memory_matrix])
        ctx = [0.0] * len(query_state)
        for w, mem_vec in zip(weights, memory_matrix):
            ctx = [c + w * m for c, m in zip(ctx, mem_vec)]
        return ctx

    def generate(
        self,
        query: str,
        memory_matrix: List[List[float]],
        tau: float = 0.3,
        top_p: float = 0.85,
    ) -> Tuple[str, List[Dict[str, float]]]:
        state_vec = self.embedder.embed(query)
        chosen_sentences: List[str] = []
        diagnostics: List[Dict[str, float]] = []

        for slot_candidates in self.phrase_bank:
            # 1. Cross-Attention ke memori (Attention-MoE + jejak MCTS)
            attended_ctx = self._cross_attend(state_vec, memory_matrix)

            # 2. Hitung logit kandidat frasa & Temperature-Scaled Softmax
            logits = [dot(attended_ctx, self.embedder.embed(c)) * 5.0 for c in slot_candidates]
            probs = softmax(logits, tau=tau)

            # 3. Filter Nucleus (Top-p)
            ranked = sorted(zip(slot_candidates, probs), key=lambda x: x[1], reverse=True)
            nucleus: List[Tuple[str, float]] = []
            cum_prob = 0.0
            for phrase, p in ranked:
                nucleus.append((phrase, p))
                cum_prob += p
                if cum_prob >= top_p:
                    break

            # Normalisasi ulang dan sampling dari nucleus
            norm_total = sum(p for _, p in nucleus)
            r = self.rng.random() * norm_total
            acc = 0.0
            picked_phrase, picked_prob = nucleus[0]
            for phrase, p in nucleus:
                acc += p
                if r <= acc:
                    picked_phrase, picked_prob = phrase, p
                    break

            chosen_sentences.append(picked_phrase)
            diagnostics.append({"nucleus_size": len(nucleus), "picked_prob": round(picked_prob, 3)})

            # Perbarui state autoregresif dengan kalimat yang baru dipilih
            new_emb = self.embedder.embed(picked_phrase)
            state_vec = layer_norm([0.5 * s + 0.5 * n for s, n in zip(state_vec, new_emb)])

        return " ".join(chosen_sentences), diagnostics


# ==============================================================================
# PIPELINE GABUNGAN: META-ALGORITMA AI-ANALYZER
# ==============================================================================

def run_ai_analyzer() -> None:
    corpus = {
        "DOC-1": "Graf HNSW mencari tetangga vektor terdekat dalam kompleksitas O(log N) dan digabungkan dengan BM25 via RRF untuk presisi tinggi.",
        "DOC-2": "Sparse Mixture of Experts hanya mengaktifkan top-k pakar per token sehingga menghemat komputasi dibandingkan model dense penuh.",
        "DOC-3": "MCTS dengan rumus PUCT dan Process Reward Model memverifikasi setiap langkah penalaran saat test-time compute.",
        "DOC-4": "Temperature rendah dan Nucleus Top-p sampling menjaga konsistensi fakta serta mengurangi halusinasi pada sintesis teks.",
        "DOC-5": "Kombinasi lapisan Mamba SSM dan Attention memungkinkan pemrosesan konteks sangat panjang dengan penggunaan memori efisien.",
    }

    query = "Bagaimana cara membuat sistem AI analisis yang akurat saat pencarian dan kuat dalam verifikasi penalaran?"

    embedder = DeterministicEmbedder(dim=16)

    # --- TAHAP 1: PENCARIAN HIBRIDA (HNSW + BM25 + RRF) ---
    retriever = HybridRetriever(embedder=embedder, k_rrf=60)
    retriever.index(corpus)
    top_docs = retriever.search(query, top_k=3)

    print("=== 1. PENCARIAN HIBRIDA (HNSW + BM25 + RRF) ===")
    for doc_id, rrf_score, text in top_docs:
        print(f"  [{doc_id}] RRF={rrf_score:.4f} | {text}")

    # --- TAHAP 2: PERHITUNGAN INTI (ATTENTION + SPARSE MoE) ---
    input_vectors = [embedder.embed(query)] + [embedder.embed(text) for _, _, text in top_docs]
    compute_block = AttentionMoEBlock(d_model=16, d_hidden=24, num_experts=4, top_k=2)
    contextual_reps, attn_weights, expert_usage = compute_block.forward(input_vectors)

    # Ambil representasi pooled (vektor kueri yang sudah diperkaya konteks dokumen)
    pooled_context = contextual_reps[0]

    print("\n=== 2. PERHITUNGAN INTI (ATTENTION + SPARSE MoE) ===")
    print(f"  Bobot Attention kueri ke [Query, Top-3 Docs]: {[round(w, 3) for w in attn_weights[0]]}")
    print(f"  Aktivasi Pakar Sparse MoE (top-2 dari 4): {dict(expert_usage)}")

    # --- TAHAP 3: PENELUSURAN PENALARAN (MCTS-PUCT + PRM) ---
    mcts = MCTSReasoningEngine(embedder=embedder, c_puct=1.4, max_depth=3)
    best_path, path_q = mcts.search(query, pooled_context, top_docs, budget=32)

    print("\n=== 3. PENELUSURAN PENALARAN (MCTS-PUCT + PRM) ===")
    for node in best_path:
        print(f"  Depth {node.depth} (N={node.visits_n:2d}, Q={node.q_value:.3f}): {node.step_text}")
    print(f"  Skor Validitas Jalur Terbaik (PRM Q): {path_q:.3f}")

    # --- TAHAP 4: PENDESKRIPSIAN (CROSS-ATTENTION + TOP-p) ---
    memory_matrix = contextual_reps + [embedder.embed(n.step_text) for n in best_path[1:]]
    synthesizer = NucleusTextSynthesizer(embedder=embedder)
    final_description, diag = synthesizer.generate(query, memory_matrix, tau=0.3, top_p=0.85)

    print("\n=== 4. PENDESKRIPSIAN & SINTESIS (CROSS-ATTENTION + TOP-p) ===")
    print(f"  Diagnostik Sampling per Slot: {diag}")
    print(f"  Hasil Deskripsi:\n  \"{final_description}\"")


if __name__ == "__main__":
    run_ai_analyzer()