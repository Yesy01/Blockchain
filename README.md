# BlockChain & TxHandler (UTXO-based)

I built a Java node for [Bitcoin and Cryptocurrency Technologies, Assignment 3](Assignment3.pdf). It validates transactions against unspent transaction outputs (UTXOs), handles competing branches and selects a chain tip for mining.

I implemented `BlockChain.java` and reused my transaction handler from Assignment 1. The two `Test*.java` programs are local checks. The course supplied the supporting data structures and block processing code.

## Files

```
BlockChain.java      # Chain with forks, cutoff window, UTXO snapshots per node, tie-break by oldest
TxHandler.java       # UTXO rules + greedy accept loop; exposes getUTXOPool()
TestBlockChain.java  # Local test: spend coinbase, tie-break at same height, cutoff rejection
TestTxHandler.java   # Local test: valid spend, double-spend rejection, negative output rejection
BlockHandler.java    # Provided by course (block processing and creation)
Block.java           # Provided by course (hash-linked block; coinbase to miner)
Transaction.java     # Provided by course (inputs, outputs, signatures)
UTXO.java / UTXOPool.java / TransactionPool.java / ByteArrayWrapper.java # Provided
Crypto.java          # Provided; exposes verifySignature(pub, msg, sig)
```


## Build & Run

From the repository root, use a JDK (tested with JDK 21). Compile into a separate directory so the tests use the newly built classes.

```bash
mkdir -p build
javac -d build *.java
java -cp build TestTxHandler
java -cp build TestBlockChain
```

Expected output

```text
[PASS] TestTxHandler completed.
[PASS] TestBlockChain completed.
```

## Algorithm Summary

### TxHandler
A transaction is **valid** iff:
1. Every input refers to an existing UTXO in the current pool.
2. Each input’s signature verifies against the referenced output’s public key.
3. No UTXO is claimed twice within the same transaction.
4. All outputs have non‑negative values.
5. Sum(inputs) ≥ Sum(outputs).

`handleTxs()` greedily accepts any tx valid under the current pool, updating the pool as it goes, until no more progress is possible (enables dependent tx sequences). `getUTXOPool()` returns a defensive copy of the working pool.

### BlockChain
Rules enforced when adding a block:
- **Parent required**: block must reference an existing parent (`prevHash != null` and known).
- **Cutoff window**: new block height must be `> maxHeight - CUT_OFF_AGE` (with `CUT_OFF_AGE = 10`).
- **Set validity**: all block transactions must be jointly valid per `TxHandler` against the parent’s UTXO state.
- **Coinbase**: coinbase outputs are added to the child’s UTXO set (spendable in the next block).
- **Genesis uniqueness**: only the constructor accepts a null‑parent (genesis).
- **Tie-break**: if multiple tips share max height, the **oldest** is the max (tracked via `arrival` counter).
- **Pruning**: after updating max, remove entries with `height < maxHeight - CUT_OFF_AGE` from the lookup index. Parent references can still retain older nodes in memory.

APIs:
- `getMaxHeightBlock()` → current best tip.
- `getMaxHeightUTXOPool()` → defensive copy of UTXOs at the best tip (for mining/extension).
- `getTransactionPool()` → shared pool of pending transactions.
- `addTransaction(tx)` → add to global pool.
- `addBlock(block)` → validate + extend if allowed; remove included txs from global pool.

## Testing Notes

- **TestTxHandler** builds a coinbase‑like UTXO and checks: valid spend accepted; double‑spend rejected; negative‑output rejected.
- **TestBlockChain** constructs a real genesis block; creates a valid spend (uses Java’s `Signature` API to sign test inputs); checks tie‑break and cutoff rejection.



## Why this matters (crypto link)

- Exercises **digital signatures** (authenticity), **collision‑resistant hashes** (block IDs), **hash‑linked structures** (tamper evidence), and **UTXO semantics** (double‑spend prevention)—core foundations I’ll reuse in cryptography and distributed systems.
