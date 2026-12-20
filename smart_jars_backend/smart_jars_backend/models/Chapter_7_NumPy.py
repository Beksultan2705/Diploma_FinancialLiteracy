"""Chapter 7: optimization and regularization. Offline NumPy lab.
Run: python Chapter_7_Lab.py --out results
Use --seeds 7 17 27 for repeated experiments. Test data are used only for
one final evaluation per seed after selecting a configuration on validation.
"""
import argparse
import csv
import json
from pathlib import Path
import numpy as np


def sigmoid(s):
    return np.exp(-np.logaddexp(0.0, -s))


def make_data(seed=42):
    rng = np.random.default_rng(seed)
    X = rng.normal(size=(900, 10))
    y = ((X[:, 0] * X[:, 1] + 0.5 * X[:, 2]) > 0).astype(float)[:, None]
    flip = rng.random((900, 1)) < 0.08
    y = np.where(flip, 1-y, y)
    order = rng.permutation(len(X))
    tr, va, te = order[:450], order[450:675], order[675:]
    mu, sd = X[tr].mean(0), X[tr].std(0)
    sd = np.where(sd == 0, 1, sd)
    X = (X-mu)/sd  # training statistics only
    return (X[tr], y[tr]), (X[va], y[va]), (X[te], y[te])


def initialize(d=10, h=32, seed=7):
    rng = np.random.default_rng(seed)
    return {'W1': rng.normal(size=(d, h))*np.sqrt(2/d),
            'b1': np.zeros((1, h)),
            'W2': rng.normal(size=(h, 1))*np.sqrt(1/h),
            'b2': np.zeros((1, 1))}


def forward(P, X, drop=0.0, rng=None):
    z = X @ P['W1'] + P['b1']
    a = np.maximum(z, 0)
    mask = np.ones_like(a)
    if drop:
        if rng is None:
            raise ValueError('Training dropout requires a random generator')
        mask = (rng.random(a.shape) >= drop)/(1-drop)
    h = a*mask
    s = h @ P['W2'] + P['b2']
    return s, (X, z, h, mask)


def loss_grad(P, X, y, l2=0.0, drop=0.0, rng=None):
    s, (X, z, h, mask) = forward(P, X, drop, rng)
    data_loss = np.mean(np.logaddexp(0, s)-y*s)
    penalty = l2/2 * sum(np.sum(P[k]**2) for k in ('W1', 'W2'))
    ds = (sigmoid(s)-y)/len(X)
    dh = (ds @ P['W2'].T)*mask*(z > 0)
    grads = {'W2': h.T @ ds + l2*P['W2'],
             'b2': ds.sum(0, keepdims=True),
             'W1': X.T @ dh + l2*P['W1'],
             'b1': dh.sum(0, keepdims=True)}
    return float(data_loss+penalty), grads


def evaluate(P, X, y):
    s, _ = forward(P, X)  # no dropout, no L2 in reported data loss
    return (float(np.mean(np.logaddexp(0, s)-y*s)),
            float(np.mean((s >= 0) == y)))


class Optimizer:
    """Momentum uses u=beta*u+g; Adam uses bias-corrected moments."""
    def __init__(self, P, kind='adam', lr=0.003):
        self.kind, self.lr, self.t = kind, lr, 0
        self.m = {k: np.zeros_like(v) for k, v in P.items()}
        self.v = {k: np.zeros_like(v) for k, v in P.items()}

    def step(self, P, G):
        self.t += 1  # once per mini-batch, not once per parameter
        for k in P:
            g = G[k]
            if self.kind == 'sgd':
                update = g
            elif self.kind == 'momentum':
                self.m[k] = 0.9*self.m[k]+g
                update = self.m[k]
            elif self.kind == 'adam':
                self.m[k] = 0.9*self.m[k]+0.1*g
                self.v[k] = 0.999*self.v[k]+0.001*g*g
                mh = self.m[k]/(1-0.9**self.t)
                vh = self.v[k]/(1-0.999**self.t)
                update = mh/(np.sqrt(vh)+1e-8)
            else:
                raise ValueError(self.kind)
            P[k] -= self.lr*update


def train(config, train_data, val_data, seed=7, epochs=160, batch=32):
    P = initialize(seed=seed)
    opt = Optimizer(P, config['optimizer'], config['lr'])
    shuffle_rng = np.random.default_rng(seed+100)
    dropout_rng = np.random.default_rng(seed+200)
    X, y = train_data
    best_loss, best_epoch, wait = float('inf'), 0, 0
    best = {k: v.copy() for k, v in P.items()}
    history = []
    for epoch in range(1, epochs+1):
        ids = shuffle_rng.permutation(len(X))
        for start in range(0, len(X), batch):
            ix = ids[start:start+batch]
            _, grads = loss_grad(P, X[ix], y[ix], config['l2'],
                                 config['dropout'], dropout_rng)
            opt.step(P, grads)
        tl, ta = evaluate(P, *train_data)
        vl, va = evaluate(P, *val_data)
        history.append([epoch, tl, vl, ta, va])
        if vl < best_loss:
            best_loss, best_epoch, wait = vl, epoch, 0
            best = {k: v.copy() for k, v in P.items()}
        else:
            wait += 1
        if config['patience'] and wait >= config['patience']:
            break
    # All candidates use best validation checkpoint under the same rule.
    return best, history, best_epoch


def checks():
    # Finite differences verify all parameter gradients including L2.
    P = initialize(d=2, h=3)
    X = np.array([[0.2, -0.7], [0.9, 0.4]])
    y = np.array([[1.0], [0.0]])
    _, G = loss_grad(P, X, y, l2=0.03)
    err = 0.0
    for k in P:
        for ix in np.ndindex(P[k].shape):
            old = P[k][ix]
            P[k][ix] = old+1e-6
            plus, _ = loss_grad(P, X, y, l2=0.03)
            P[k][ix] = old-1e-6
            minus, _ = loss_grad(P, X, y, l2=0.03)
            P[k][ix] = old
            err = max(err, abs((plus-minus)/2e-6-G[k][ix]))
    assert err < 1e-6, err
    P = {'w': np.array([1.0])}
    opt = Optimizer(P, 'momentum', 0.1)
    opt.step(P, {'w': np.array([2.0])})
    opt.step(P, {'w': np.array([1.0])})
    assert np.allclose(P['w'], [0.52])
    P = {'w': np.array([1.0])}
    opt = Optimizer(P)
    opt.step(P, {'w': np.array([2.0])})
    assert np.allclose(P['w'], [0.997])
    print(f'Gradient check maximum absolute error: {err:.3e}')


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--out', default='results')
    parser.add_argument('--seeds', nargs='+', type=int, default=[7])
    parser.add_argument('--epochs', type=int, default=160)
    args = parser.parse_args()
    out = Path(args.out); out.mkdir(parents=True, exist_ok=True)
    checks()
    configs = [
        dict(name='SGD', optimizer='sgd', lr=0.03, l2=0, dropout=0, patience=0),
        dict(name='Momentum', optimizer='momentum', lr=0.01, l2=0, dropout=0, patience=0),
        dict(name='Adam', optimizer='adam', lr=0.003, l2=0, dropout=0, patience=0),
        dict(name='Adam_regularized', optimizer='adam', lr=0.003, l2=0.001, dropout=0.2, patience=15)]
    train_data, val_data, test_data = make_data()
    records = []
    for seed in args.seeds:
        candidates = []
        for c in configs:
            P, hist, be = train(c, train_data, val_data, seed, args.epochs)
            vl, va = evaluate(P, *val_data)
            candidates.append((vl, P, c['name']))
            records.append(dict(seed=seed, name=c['name'], best_epoch=be,
                                epochs_run=len(hist), val_loss=vl, val_accuracy=va))
            with (out/f"{c['name']}_{seed}.csv").open('w') as f:
                writer = csv.writer(f)
                writer.writerow(['epoch','train_loss','val_loss','train_accuracy','val_accuracy'])
                writer.writerows(hist)
        _, winner, name = min(candidates, key=lambda v:v[0])
        test_loss, test_acc = evaluate(winner, *test_data)
        records.append(dict(seed=seed, selected=name, test_loss=test_loss,
                            test_accuracy=test_acc))
    (out/'summary.json').write_text(json.dumps(records, indent=2))
    (out/'configs.json').write_text(json.dumps(configs, indent=2))
    print(json.dumps(records, indent=2))
    print('One fixed data split. Multiple seeds vary initialization and training randomness.')


if __name__ == '__main__':
    main()
