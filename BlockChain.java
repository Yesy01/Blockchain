import java.util.*;

public class BlockChain {

    public static final int CUT_OFF_AGE = 10;

    private static final class Node {
        final Block block;
        final Node parent;
        final int height;
        final UTXOPool utxoPool;  // post-state after applying this block's txs + coinbase
        final long arrival;

        Node(Block block, Node parent, int height, UTXOPool utxoPool, long arrival) {
            this.block = block;
            this.parent = parent;
            this.height = height;
            this.utxoPool = utxoPool;
            this.arrival = arrival;
        }
    }

    private final Map<ByteArrayWrapper, Node> index = new HashMap<>();
    private Node maxNode;
    private long arrivalCounter = 0;
    private final TransactionPool txPool = new TransactionPool();

    public BlockChain(Block genesis) {
        if (genesis == null) throw new IllegalArgumentException("genesis == null");

        UTXOPool pool = new UTXOPool();
        Transaction coinbase = genesis.getCoinbase();
        byte[] cbHash = coinbase.getHash();
        for (int i = 0; i < coinbase.numOutputs(); i++) {
            UTXO utxo = new UTXO(cbHash, i);
            pool.addUTXO(utxo, coinbase.getOutput(i));
        }

        Node g = new Node(genesis, null, 1, pool, arrivalCounter++);
        index.put(new ByteArrayWrapper(genesis.getHash()), g);
        maxNode = g;
    }

    public Block getMaxHeightBlock() {
        return maxNode.block;
    }

    public UTXOPool getMaxHeightUTXOPool() {
        return new UTXOPool(maxNode.utxoPool);
    }

    // CHANGE #1: return the single global mempool (not a copy)
    public TransactionPool getTransactionPool() {
        return txPool;
    }

    public void addTransaction(Transaction tx) {
        if (tx != null) txPool.addTransaction(tx);
    }

    public boolean addBlock(Block block) {
        if (block == null) return false;

        byte[] prevHash = block.getPrevBlockHash();
        if (prevHash == null) return false; // disallow new genesis

        Node parent = index.get(new ByteArrayWrapper(prevHash));
        if (parent == null) return false; // orphan

        int newHeight = parent.height + 1;
        int maxHeight = maxNode.height;
        if (newHeight <= maxHeight - CUT_OFF_AGE) return false;

        // Start from the parent's POST-STATE
        UTXOPool base = new UTXOPool(parent.utxoPool);
        TxHandler handler = new TxHandler(base);

        Transaction[] txs = block.getTransactions().toArray(new Transaction[0]);
        Transaction[] accepted = handler.handleTxs(txs);
        if (accepted.length != txs.length) return false; // require full-set validity

        // CHANGE #2: use the UPDATED pool from TxHandler (not the original copy)
        UTXOPool updated = handler.getUTXOPool();

        // Add THIS block's coinbase AFTER validating the tx set
        addCoinbaseToPool(block, updated);

        Node child = new Node(block, parent, newHeight, updated, arrivalCounter++);
        index.put(new ByteArrayWrapper(block.getHash()), child);

        if (newHeight > maxNode.height ||
           (newHeight == maxNode.height && child.arrival < maxNode.arrival)) {
            maxNode = child;
            pruneBelow(maxNode.height - CUT_OFF_AGE);
        }

        // Remove included txs from the global mempool
        for (Transaction t : txs) {
            txPool.removeTransaction(t.getHash());
        }

        return true;
    }

    private void addCoinbaseToPool(Block block, UTXOPool pool) {
        Transaction coinbase = block.getCoinbase();
        byte[] cbHash = coinbase.getHash();
        for (int i = 0; i < coinbase.numOutputs(); i++) {
            UTXO utxo = new UTXO(cbHash, i);
            pool.addUTXO(utxo, coinbase.getOutput(i));
        }
    }

    private void pruneBelow(int keepFromHeight) {
        if (keepFromHeight <= 0) return;
        Iterator<Map.Entry<ByteArrayWrapper, Node>> it = index.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<ByteArrayWrapper, Node> e = it.next();
            Node n = e.getValue();
            if (n.height < keepFromHeight) {
                it.remove();
            }
        }
    }
}
