/*
 * konpetolin 統一の SW ページ側クライアント（P2・`doc/plan-p2-pwa-shell.md` §2）。
 *
 * 役割は 2 つだけ: ①`./sw.js` の登録（http(s) 限定・無ければ黙る）②更新の知らせのバー。
 * **自動 reload はどこにもしない** ―― reload するのはユーザーがバーのボタンを押した瞬間だけ
 * （KP 12-28 実バグ修正: 自動 reload は作業中の状態を無断で食いにした。KM D-144 と同じ判断）。
 *
 * 更新の伝わり方は SW の設定（BUILD.skipWaiting）で 2 経路あるが、この 1 本が両方吸収する:
 * - skipWaiting=false（KM 型）: 新しい SW が `waiting` で待機 → バー表示 →
 *   ボタンは `SKIP_WAITING` を送り、`controllerchange` で 1 回だけ reload（KM D-168）。
 * - skipWaiting=true（KP 型）: 新しい SW が即 activate して `controllerchange` が来る
 *   （登録前から controller が在ったときだけ＝初回の制御取得では出さない）→ バー表示 →
 *   ボタンは通常 reload。「あとで」でバーを閉じられる。
 *
 * 様式は自己完結の inline style。`--kl-*`（konpetolin CSS）が読める環境ではテーマに追随し、
 * 読めない環境ではフォールバック色で standalone に動く。`#root` の外に出すのでアプリの
 * 画面差し替えに消されない。
 */
(function () {
  "use strict";
  if (!location.protocol.startsWith("http")) {
    // `konpe://` など自前 scheme と非 secure context は SW を持てない（コンソールを汚さない）
    return;
  }
  if (!("serviceWorker" in navigator)) {
    return;
  }

  window.addEventListener("load", function () {
    var hadController = !!navigator.serviceWorker.controller;
    var reloaded = false;
    var registrationPromise = navigator.serviceWorker.register("./sw.js");
    registrationPromise.catch(function (e) {
      // dev（sw.js 無し）は 404 で黙る。構造的に「dev は SW なし」（KM D-143）
      console.warn("SW register failed", e);
    });

    // 経路②: skipWaiting=true の更新。初回の制御取得（hadController=false）は「新旧の引き継ぎ」なので出さない
    navigator.serviceWorker.addEventListener("controllerchange", function () {
      if (reloaded) {
        return; // ボタン → SKIP_WAITING → 踏み替えの controllerchange は上で reload 済み
      }
      if (!hadController) {
        return;
      }
      showBar();
    });

    registrationPromise.then(function (registration) {
      // 経路①: skipWaiting=false の更新。待機中の新 SW が在るときだけ出す
      // （controller が在るとき＝初回 install ではなく更新、と判る）
      if (registration.waiting && navigator.serviceWorker.controller) {
        showBar(registration);
      }
      registration.addEventListener("updatefound", function () {
        var installing = registration.installing;
        if (!installing) {
          return;
        }
        installing.addEventListener("statechange", function () {
          if (installing.state === "installed" && navigator.serviceWorker.controller) {
            showBar(registration);
          }
        });
      });
    });

    function showBar(registration) {
      if (document.getElementById("sw-update")) {
        return; // 既に出ている
      }
      var bar = document.createElement("div");
      bar.id = "sw-update";
      bar.setAttribute(
        "style",
        [
          "display:flex",
          "position:fixed",
          "inset:auto 0 0 0",
          "z-index:2147483647",
          "align-items:center",
          "justify-content:space-between",
          "gap:12px",
          "padding:12px 16px calc(12px + env(safe-area-inset-bottom))",
          "background:var(--kl-surface,#1c2026)",
          "color:var(--kl-text,#e8eaed)",
          "font:14px system-ui",
          "box-shadow:0 -2px 8px rgba(0,0,0,.4)",
        ].join(";"),
      );
      var label = document.createElement("span");
      label.textContent = "新しいアプリが配信されています。";
      var actions = document.createElement("span");
      actions.setAttribute("style", "display:flex;gap:8px;flex:none");
      var reloadBtn = document.createElement("button");
      reloadBtn.type = "button";
      reloadBtn.textContent = "リロード";
      reloadBtn.setAttribute(
        "style",
        // 黄緑地の上の文字は `--kl-on-accent`（P10 正書・両テーマ茶）。経緯: 旧版は `--kl-text` 参照で、
        // ①バーは定義上**更新前の旧ページ**に出るため旧トークン（旧ライト text=黒）で黒文字に見えた
        // ②ダークでは星黄文字が黄緑地になって约定違反。fallback は茶リテラル（旧ページでも読める）
        "padding:8px 16px;border:0;border-radius:8px;background:var(--kl-accent,#4f8cff);color:var(--kl-on-accent,#a55f33);font:14px system-ui",
      );
      var laterBtn = document.createElement("button");
      laterBtn.type = "button";
      laterBtn.textContent = "あとで";
      laterBtn.setAttribute(
        "style",
        "padding:8px 16px;border:1px solid currentColor;border-radius:8px;background:transparent;color:inherit;font:14px system-ui",
      );
      actions.appendChild(reloadBtn);
      actions.appendChild(laterBtn);
      bar.appendChild(label);
      bar.appendChild(actions);
      document.body.appendChild(bar);

      reloadBtn.addEventListener("click", function () {
        var waiting = registration && registration.waiting;
        if (!waiting) {
          // skipWaiting=true 系（バーが出た時点で新世代は活性）＋待機が既に踏み替わった場合
          location.reload();
          return;
        }
        navigator.serviceWorker.addEventListener("controllerchange", function () {
          if (reloaded) {
            return;
          }
          reloaded = true;
          location.reload();
        });
        waiting.postMessage("SKIP_WAITING");
      });
      laterBtn.addEventListener("click", function () {
        bar.remove(); // 「あとで」は閉じるだけ。旧世代は cache 完結で動き続ける
      });
    }
  });
})();
