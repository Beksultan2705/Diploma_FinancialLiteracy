from math import exp, log1p, tanh, sqrt
from random import Random


def sigmoid(z):
    if z >= 0:
        return 1.0 / (1.0 + exp(-z))
    e = exp(z)
    return e / (1.0 + e)


def forward(theta, x, activation='tanh'):
    if len(x) != 2 or (len(theta) - 1) % 4:
        raise ValueError('Expected two inputs and 4*H+1 parameters')
    h = (len(theta) - 1) // 4
    if h < 1 or activation not in ('tanh', 'relu'):
        raise ValueError('Use at least one hidden unit and tanh or relu')
    z = [theta[3*j]*x[0] + theta[3*j+1]*x[1] + theta[3*j+2]
         for j in range(h)]
    a = [tanh(v) if activation == 'tanh' else max(0.0, v) for v in z]
    logit = sum(theta[3*h+j]*a[j] for j in range(h)) + theta[-1]
    return z, a, logit, sigmoid(logit)


def loss_grad(theta, X, Y, activation='tanh'):
    if not X or len(X) != len(Y) or any(y not in (0, 1) for y in Y):
        raise ValueError('Nonempty matched data and binary labels required')
    grad = [0.0] * len(theta)
    loss = 0.0
    h = (len(theta) - 1) // 4
    for x, y in zip(X, Y):
        z, a, logit, p = forward(theta, x, activation)
        # Binary cross-entropy directly from logits, numerically stable.
        loss += max(logit, 0.0) - y*logit + log1p(exp(-abs(logit)))
        delta = p - y
        grad[-1] += delta
        for j in range(h):
            grad[3*h+j] += delta*a[j]
            derivative = 1-a[j]**2 if activation == 'tanh' else float(z[j] > 0)
            hidden_delta = theta[3*h+j]*delta*derivative
            grad[3*j] += hidden_delta*x[0]
            grad[3*j+1] += hidden_delta*x[1]
            grad[3*j+2] += hidden_delta
    n = len(X)
    return loss/n, [v/n for v in grad]


def gradient_check(theta, X, Y, activation='tanh', eps=1e-5):
    _, analytic = loss_grad(theta, X, Y, activation)
    numerical = []
    for k in range(len(theta)):
        plus, minus = theta.copy(), theta.copy()
        plus[k] += eps
        minus[k] -= eps
        lp, _ = loss_grad(plus, X, Y, activation)
        lm, _ = loss_grad(minus, X, Y, activation)
        numerical.append((lp-lm)/(2*eps))
    absolute = max(abs(a-n) for a, n in zip(analytic, numerical))
    difference = sqrt(sum((a-n)**2 for a, n in zip(analytic, numerical)))
    scale = max(1e-12, sqrt(sum(a*a for a in analytic))
                + sqrt(sum(n*n for n in numerical)))
    return absolute, difference/scale


def train(theta, X, Y, rate=0.1, epochs=5000):
    theta = theta.copy()
    history = []
    for epoch in range(epochs):
        loss, grad = loss_grad(theta, X, Y)
        if epoch % 1000 == 0:
            history.append((epoch, loss))
        # All gradients come from the same old parameters.
        theta = [w-rate*g for w, g in zip(theta, grad)]
    history.append((epochs, loss_grad(theta, X, Y)[0]))
    return theta, history


def main():
    # Task 1 & 2: Chapter 5 network with target y=1 and finite-difference checks
    print('=== TASK 1 & 2: Chapter 5 Network & Gradient Checks ===')
    theta = [1, -1, 0, 0.5, 1, -1, 2, -1, -0.5]
    loss, grad = loss_grad(theta, [[2, 1]], [1], 'relu')
    updated = [w-0.1*g for w, g in zip(theta, grad)]
    new_loss, _ = loss_grad(updated, [[2, 1]], [1], 'relu')
    print('Lecture forward:', forward(theta, [2, 1], 'relu'))
    print('Lecture loss:', loss)
    print('Nine gradients:', grad)
    print('After one update:', forward(updated, [2, 1], 'relu'))
    print('New loss:', new_loss)
    abs_err, rel_err = gradient_check(theta, [[2, 1]], [1], 'relu')
    print(f'Lecture gradient check -> Max Absolute Error: {abs_err:.2e}, Relative Error: {rel_err:.2e}')
    assert new_loss < loss
    assert abs_err < 1e-7

    # Task 3: Train XOR with default rate=0.1
    print('\n=== TASK 3: XOR Training (rate=0.1, seed=1, epochs=5000) ===')
    X = [(0, 0), (0, 1), (1, 0), (1, 1)]
    Y = [0, 1, 1, 0]
    rng, hidden_units = Random(1), 4
    initial = [rng.uniform(-1, 1) for _ in range(4*hidden_units+1)]
    check = gradient_check(initial, X, Y)
    print(f'XOR gradient check -> Max Absolute: {check[0]:.2e}, Relative: {check[1]:.2e}')
    assert check[0] < 1e-7
    learned, history = train(initial, X, Y, rate=0.1, epochs=5000)
    print('Epoch, mean loss:', [(ep, round(l, 6)) for ep, l in history])
    probabilities = [forward(learned, x)[-1] for x in X]
    predictions = [int(p >= 0.5) for p in probabilities]
    print('XOR probabilities:', [round(p, 6) for p in probabilities])
    print('Predictions:', predictions, 'Targets:', Y)
    assert predictions == Y

    # Task 4: Compare learning rates 0.01, 0.1, and 1.0 at fixed seed=1 and budget=5000 epochs
    print('\n=== TASK 4: Learning Rate Comparison (Fixed seed=1, budget=5000 epochs) ===')
    for lr in [0.01, 0.1, 1.0]:
        rng_exp = Random(1)
        init_weights = [rng_exp.uniform(-1, 1) for _ in range(4*hidden_units+1)]
        w_learned, lr_history = train(init_weights, X, Y, rate=lr, epochs=5000)
        probs = [forward(w_learned, x)[-1] for x in X]
        preds = [int(p >= 0.5) for p in probs]
        final_loss = lr_history[-1][1]
        print(f'\nLearning Rate: {lr}')
        print(f'  Loss History: {[(ep, round(l, 6)) for ep, l in lr_history]}')
        print(f'  Final Loss: {final_loss:.6f}')
        print(f'  Probabilities: {[round(p, 4) for p in probs]}')
        print(f'  Predicted Classes: {preds} (Correct: {preds == Y})')

    # Task 5: Explanation of one key limitation
    print('\n=== TASK 5: Model & Training Limitation ===')
    limitation = (
        "Limitation (Generalization & Evaluation): The XOR dataset has only 4 samples, "
        "and the model is trained and evaluated on the exact same 4 points without a "
        "held-out validation/test set. Therefore, achieving zero classification error "
        "only demonstrates memorization (training fit) on a toy problem rather than "
        "generalization to unseen data. Additionally, full-batch vanilla gradient descent "
        "with a fixed learning rate can get trapped in saddle points or local minima on "
        "more complex, non-convex loss landscapes."
    )
    print(limitation)


if __name__ == '__main__':
    main()
