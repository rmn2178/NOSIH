/* =========================================================================
   NOSIH · INTERACTIVE DAG CANVAS ENGINE (2D & 3D ORBITAL)
   Zero external dependencies — pure Canvas 2D + 3D perspective projection.
   ========================================================================= */

(function (global) {
  'use strict';

  const SEMANTIC_COLORS = {
    sage: '#4F8A6B',
    ochre: '#B87A3D',
    steel: '#4A749E',
    brass: '#A68B46',
    slate: '#6E757F',
    crimson: '#A94442'
  };

  class NosihGraph {
    constructor(canvas, options = {}) {
      this.canvas = canvas;
      this.ctx = canvas.getContext('2d');
      this.onSelect = options.onSelect || function () {};
      this.onHover = options.onHover || function () {};
      this.onCountsChange = options.onCountsChange || function () {};

      this.allNodes = [];
      this.allEdges = [];
      this.lens = 'lineage';
      this.projection = '2d'; // '2d' | '3d'
      this.timeIndex = 999;
      this.diffMode = false;
      this.diffHighlights = { nodes: new Set(), edges: new Set() };

      this.selected = null; // { kind: 'node'|'edge', id: string }
      this.hovered = null;
      this.collapsedNodes = new Set();

      // 2D camera state
      this.panX = 0;
      this.panY = 0;
      this.zoom = 1.0;

      // 3D orbital camera state
      this.yaw = -0.42;
      this.pitch = 0.36;
      this.zoom3d = 1.0;

      // Interaction state
      this.isDragging = false;
      this.dragMoved = false;
      this.lastX = 0;
      this.lastY = 0;
      this.projectedNodes = [];
      this.projectedEdges = [];

      this._bindEvents();
      this.resize();
    }

    setData(nodes, edges) {
      this.allNodes = nodes || [];
      this.allEdges = edges || [];
      this.fitView();
      this.render();
    }

    setLens(lens) {
      this.lens = lens;
      this.render();
    }

    setProjection(mode) {
      this.projection = mode === '3d' ? '3d' : '2d';
      this.render();
    }

    setTimeState(timeIndex, diffMode, diffHighlights) {
      this.timeIndex = timeIndex;
      this.diffMode = !!diffMode;
      this.diffHighlights = diffHighlights || { nodes: new Set(), edges: new Set() };
      this.render();
    }

    setSelected(selection) {
      this.selected = selection;
      this.render();
    }

    expandAll() {
      this.collapsedNodes.clear();
      this.render();
    }

    zoomBy(factor) {
      if (this.projection === '3d') {
        this.zoom3d = Math.max(0.45, Math.min(2.4, this.zoom3d * factor));
      } else {
        this.zoom = Math.max(0.35, Math.min(2.6, this.zoom * factor));
      }
      this.render();
    }

    fitView() {
      const parent = this.canvas.parentElement;
      if (!parent) return;
      const rect = parent.getBoundingClientRect();
      const w = rect.width || this.width || 800;
      const h = rect.height || this.height || 500;
      this.panX = w / 2;
      this.panY = h / 2;
      this.zoom = Math.min(1.05, Math.max(0.65, w / 820));
      this.yaw = -0.42;
      this.pitch = 0.36;
      this.zoom3d = Math.min(1.05, Math.max(0.7, w / 860));
      this.render();
    }

    resize() {
      const parent = this.canvas.parentElement;
      if (!parent) return;
      const rect = parent.getBoundingClientRect();
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      this.width = Math.max(200, rect.width);
      this.height = Math.max(200, rect.height);
      this.canvas.width = Math.round(this.width * dpr);
      this.canvas.height = Math.round(this.height * dpr);
      this.ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      if (this.panX === 0 && this.panY === 0) {
        this.panX = this.width / 2;
        this.panY = this.height / 2;
      }
      this.render();
    }

    _themeColors() {
      const styles = getComputedStyle(document.documentElement);
      return {
        canvas: styles.getPropertyValue('--bg-canvas').trim() || '#111315',
        surface: styles.getPropertyValue('--bg-surface').trim() || '#181B1F',
        elevated: styles.getPropertyValue('--bg-elevated').trim() || '#1E2227',
        border: styles.getPropertyValue('--border').trim() || '#272B31',
        borderStrong: styles.getPropertyValue('--border-strong').trim() || '#353B44',
        ink: styles.getPropertyValue('--ink').trim() || '#E6E8EB',
        muted: styles.getPropertyValue('--ink-muted').trim() || '#8E95A0',
        faint: styles.getPropertyValue('--ink-faint').trim() || '#636A75'
      };
    }

    _getHiddenByCollapse(visibleNodeIds) {
      const hidden = new Set();
      if (this.collapsedNodes.size === 0) return hidden;

      const childrenMap = new Map();
      for (const e of this.allEdges) {
        if (e.createdAt > this.timeIndex) continue;
        if (!childrenMap.has(e.source)) childrenMap.set(e.source, []);
        childrenMap.get(e.source).push(e.target);
      }

      const walk = (id) => {
        const kids = childrenMap.get(id) || [];
        for (const k of kids) {
          if (!hidden.has(k) && visibleNodeIds.has(k)) {
            hidden.add(k);
            walk(k);
          }
        }
      };

      for (const cid of this.collapsedNodes) {
        if (visibleNodeIds.has(cid)) walk(cid);
      }
      return hidden;
    }

    _getVisibleGraph() {
      const baseNodes = this.allNodes.filter((n) => n.createdAt <= this.timeIndex);
      const baseNodeIds = new Set(baseNodes.map((n) => n.id));
      const hidden = this._getHiddenByCollapse(baseNodeIds);

      const nodes = baseNodes.filter((n) => !hidden.has(n.id));
      const visibleIds = new Set(nodes.map((n) => n.id));

      const edges = this.allEdges.filter(
        (e) => e.createdAt <= this.timeIndex && visibleIds.has(e.source) && visibleIds.has(e.target)
      );

      return { nodes, edges, hiddenCountByParent: this._countHiddenChildren(hidden, baseNodeIds) };
    }

    _countHiddenChildren(hidden, baseNodeIds) {
      const counts = new Map();
      for (const cid of this.collapsedNodes) {
        if (!baseNodeIds.has(cid)) continue;
        let count = 0;
        const visited = new Set();
        const stack = [cid];
        while (stack.length) {
          const cur = stack.pop();
          for (const e of this.allEdges) {
            if (e.createdAt <= this.timeIndex && e.source === cur && hidden.has(e.target) && !visited.has(e.target)) {
              visited.add(e.target);
              count += 1;
              stack.push(e.target);
            }
          }
        }
        if (count > 0) counts.set(cid, count);
      }
      return counts;
    }

    _projectPoint(x, y, z) {
      if (this.projection === '2d') {
        return {
          sx: this.panX + x * this.zoom,
          sy: this.panY + y * this.zoom,
          scale: this.zoom,
          depth: 0
        };
      }
      // 3D rotation around Y (yaw) then X (pitch)
      const cosY = Math.cos(this.yaw);
      const sinY = Math.sin(this.yaw);
      const cosX = Math.cos(this.pitch);
      const sinX = Math.sin(this.pitch);

      const x1 = x * cosY - z * sinY;
      const z1 = x * sinY + z * cosY;

      const y2 = y * cosX - z1 * sinX;
      const z2 = y * sinX + z1 * cosX;

      const focal = 720;
      const perspective = focal / Math.max(180, focal + z2 + 120);
      const scale = perspective * this.zoom3d;

      return {
        sx: this.width / 2 + x1 * scale,
        sy: this.height / 2 + y2 * scale,
        scale,
        depth: z2
      };
    }

    _nodeColor(node) {
      if (this.lens === 'economics') {
        if (node.openfundBps > 0 || node.role === 'contributor') return SEMANTIC_COLORS.sage;
        if (node.status === 'Independent') return SEMANTIC_COLORS.slate;
        return SEMANTIC_COLORS.steel;
      }
      if (this.lens === 'governance') {
        if (node.governanceRole) return SEMANTIC_COLORS.brass;
        if (node.status === 'Disputed') return SEMANTIC_COLORS.crimson;
        return SEMANTIC_COLORS.slate;
      }
      if (this.lens === 'evidence') {
        if (node.containmentPct >= 50) return SEMANTIC_COLORS.ochre;
        if (node.trustLevel === 'L5') return SEMANTIC_COLORS.sage;
        return SEMANTIC_COLORS.slate;
      }
      if (this.lens === 'contributors') {
        if (node.kind === 'contributor') return SEMANTIC_COLORS.sage;
        if (node.kind === 'project') return SEMANTIC_COLORS.steel;
        return SEMANTIC_COLORS.slate;
      }
      return SEMANTIC_COLORS[node.colorKey] || SEMANTIC_COLORS.slate;
    }

    _edgeColor(edge) {
      return SEMANTIC_COLORS[edge.colorKey] || SEMANTIC_COLORS.slate;
    }

    _nodeLensSubtext(node) {
      if (this.lens === 'economics') {
        if (node.openfundBps) return `${(node.openfundBps / 100).toFixed(0)}% · ${node.openfundBps} bps`;
        if (node.sharePct) return `Split ${node.sharePct}%`;
        return node.revenueSummary || 'No split';
      }
      if (this.lens === 'governance') {
        return node.governanceSummary || node.status;
      }
      if (this.lens === 'evidence') {
        if (node.containmentPct !== undefined && node.containmentPct !== null) {
          return `${node.containmentPct}% containment`;
        }
        return `${node.trustLevel} · Verified`;
      }
      if (this.lens === 'contributors') {
        return node.sharePct ? `Contributor · ${node.sharePct}%` : node.typeLabel;
      }
      return node.typeLabel;
    }

    _isRelatedToSelection(kind, id, edges) {
      if (!this.selected) return true;
      if (this.selected.kind === kind && this.selected.id === id) return true;
      if (this.selected.kind === 'node') {
        if (kind === 'edge') {
          const edge = edges.find((e) => e.id === id);
          return edge && (edge.source === this.selected.id || edge.target === this.selected.id);
        }
        if (kind === 'node') {
          return edges.some(
            (e) =>
              (e.source === this.selected.id && e.target === id) ||
              (e.target === this.selected.id && e.source === id)
          );
        }
      }
      if (this.selected.kind === 'edge') {
        const selEdge = edges.find((e) => e.id === this.selected.id);
        if (!selEdge) return true;
        if (kind === 'node') return id === selEdge.source || id === selEdge.target;
      }
      return false;
    }

    render() {
      const ctx = this.ctx;
      const theme = this._themeColors();
      const { nodes, edges, hiddenCountByParent } = this._getVisibleGraph();
      this.onCountsChange(nodes.length, edges.length);

      ctx.clearRect(0, 0, this.width, this.height);
      ctx.fillStyle = theme.canvas;
      ctx.fillRect(0, 0, this.width, this.height);

      // Subtle Swiss cartographic background grid
      this._drawBackgroundGrid(ctx, theme);

      // Project nodes
      const nodeMap = new Map();
      this.projectedNodes = nodes.map((n) => {
        const p = this._projectPoint(n.x, n.y, n.z || 0);
        const item = { node: n, ...p };
        nodeMap.set(n.id, item);
        return item;
      });

      // In 3D mode, draw subtle vertical elevation lines to floor plane (y = 140)
      if (this.projection === '3d') {
        ctx.save();
        ctx.strokeStyle = theme.border;
        ctx.lineWidth = 1;
        ctx.setLineDash([2, 3]);
        for (const pn of this.projectedNodes) {
          const floorPt = this._projectPoint(pn.node.x, 150, pn.node.z || 0);
          ctx.beginPath();
          ctx.moveTo(pn.sx, pn.sy);
          ctx.lineTo(floorPt.sx, floorPt.sy);
          ctx.stroke();

          ctx.fillStyle = theme.borderStrong;
          ctx.beginPath();
          ctx.arc(floorPt.sx, floorPt.sy, 2, 0, Math.PI * 2);
          ctx.fill();
        }
        ctx.restore();
      }

      // Draw edges
      this.projectedEdges = [];
      for (const edge of edges) {
        const a = nodeMap.get(edge.source);
        const b = nodeMap.get(edge.target);
        if (!a || !b) continue;

        const related = this._isRelatedToSelection('edge', edge.id, edges);
        const isSelected = this.selected && this.selected.kind === 'edge' && this.selected.id === edge.id;
        const isDiff = this.diffMode && this.diffHighlights.edges.has(edge.id);

        const color = this._edgeColor(edge);
        ctx.save();
        ctx.globalAlpha = related ? (isSelected ? 1 : 0.82) : 0.16;
        ctx.strokeStyle = isSelected ? theme.ink : color;
        ctx.lineWidth = isSelected || isDiff ? 2.2 : 1.3;
        if (edge.dashed) ctx.setLineDash([5, 4]);

        // Slight curve for cleaner DAG readability
        const mx = (a.sx + b.sx) / 2;
        const my = (a.sy + b.sy) / 2;
        const dx = b.sx - a.sx;
        const dy = b.sy - a.sy;
        const len = Math.hypot(dx, dy) || 1;
        const nx = -dy / len;
        const ny = dx / len;
        const curve = edge.curve || 0;
        const cx = mx + nx * curve;
        const cy = my + ny * curve;

        ctx.beginPath();
        ctx.moveTo(a.sx, a.sy);
        ctx.quadraticCurveTo(cx, cy, b.sx, b.sy);
        ctx.stroke();
        ctx.setLineDash([]);

        // Arrowhead positioned near target perimeter
        const t = 0.82;
        const ax = (1 - t) * (1 - t) * a.sx + 2 * (1 - t) * t * cx + t * t * b.sx;
        const ay = (1 - t) * (1 - t) * a.sy + 2 * (1 - t) * t * cy + t * t * b.sy;
        const tx = 2 * (1 - t) * (cx - a.sx) + 2 * t * (b.sx - cx);
        const ty = 2 * (1 - t) * (cy - a.sy) + 2 * t * (b.sy - cy);
        const angle = Math.atan2(ty, tx);
        const headLen = 7 * Math.max(0.75, Math.min(1.15, b.scale));

        ctx.fillStyle = isSelected ? theme.ink : color;
        ctx.beginPath();
        ctx.moveTo(ax, ay);
        ctx.lineTo(ax - headLen * Math.cos(angle - 0.42), ay - headLen * Math.sin(angle - 0.42));
        ctx.lineTo(ax - headLen * Math.cos(angle + 0.42), ay - headLen * Math.sin(angle + 0.42));
        ctx.closePath();
        ctx.fill();

        // Edge label at midpoint
        const lx = 0.25 * a.sx + 0.5 * cx + 0.25 * b.sx;
        const ly = 0.25 * a.sy + 0.5 * cy + 0.25 * b.sy;
        if (related && (this.zoom > 0.6 || this.projection === '3d')) {
          const label = edge.shortLabel || edge.type;
          ctx.font = '500 10px ui-monospace, SFMono-Regular, Menlo, monospace';
          const tw = ctx.measureText(label).width;
          ctx.fillStyle = theme.canvas;
          ctx.fillRect(lx - tw / 2 - 4, ly - 7, tw + 8, 14);
          ctx.fillStyle = isSelected ? theme.ink : theme.muted;
          ctx.textAlign = 'center';
          ctx.textBaseline = 'middle';
          ctx.fillText(label, lx, ly);
        }

        ctx.restore();

        this.projectedEdges.push({ edge, a, b, cx, cy, lx, ly });
      }

      // Sort nodes back-to-front in 3D mode
      const sortedNodes = [...this.projectedNodes].sort((p1, p2) => p2.depth - p1.depth);
      this.drawOrderNodes = sortedNodes;

      for (const pn of sortedNodes) {
        const node = pn.node;
        const related = this._isRelatedToSelection('node', node.id, edges);
        const isSelected = this.selected && this.selected.kind === 'node' && this.selected.id === node.id;
        const isHovered = this.hovered && this.hovered.kind === 'node' && this.hovered.id === node.id;
        const isDiff = this.diffMode && this.diffHighlights.nodes.has(node.id);

        const w = (node.kind === 'contributor' ? 124 : 152) * Math.max(0.68, Math.min(1.25, pn.scale));
        const h = (node.kind === 'contributor' ? 42 : 52) * Math.max(0.68, Math.min(1.25, pn.scale));
        const x = pn.sx - w / 2;
        const y = pn.sy - h / 2;
        pn.box = { x, y, w, h };

        const accent = this._nodeColor(node);

        ctx.save();
        ctx.globalAlpha = related ? 1 : 0.22;

        // Diff highlight ring (crisp archival double-border, no glow)
        if (isDiff) {
          ctx.strokeStyle = SEMANTIC_COLORS.brass;
          ctx.lineWidth = 1.5;
          ctx.setLineDash([3, 2]);
          ctx.strokeRect(x - 4, y - 4, w + 8, h + 8);
          ctx.setLineDash([]);
        }

        // Card fill
        ctx.fillStyle = isSelected ? theme.elevated : theme.surface;
        ctx.strokeStyle = isSelected ? theme.ink : isHovered ? theme.borderStrong : theme.border;
        ctx.lineWidth = isSelected ? 1.6 : 1;
        this._roundRect(ctx, x, y, w, h, 4);
        ctx.fill();
        ctx.stroke();

        // Left semantic indicator bar (3px crisp hairline stripe)
        ctx.fillStyle = accent;
        ctx.fillRect(x + 1, y + 1, 3.5, h - 2);

        // Node title
        const fontSize = Math.max(10, Math.round(12 * Math.max(0.75, Math.min(1.15, pn.scale))));
        ctx.fillStyle = theme.ink;
        ctx.font = `600 ${fontSize}px -apple-system, BlinkMacSystemFont, "Inter", "Segoe UI", sans-serif`;
        ctx.textAlign = 'left';
        ctx.textBaseline = 'top';
        ctx.fillText(node.label, x + 11, y + 8);

        // Trust level pill top-right
        const badgeText = node.trustLevel || 'L3';
        ctx.font = `600 ${Math.max(8, fontSize - 3)}px ui-monospace, SFMono-Regular, Menlo, monospace`;
        ctx.fillStyle = accent;
        ctx.textAlign = 'right';
        ctx.fillText(badgeText, x + w - 8, y + 9);

        // Subtext (lens-aware)
        ctx.fillStyle = theme.muted;
        ctx.font = `400 ${Math.max(9, fontSize - 2)}px ui-monospace, SFMono-Regular, Menlo, monospace`;
        ctx.textAlign = 'left';
        ctx.fillText(this._nodeLensSubtext(node), x + 11, y + 8 + fontSize + 4);

        // Collapsed children count badge
        const hiddenCount = hiddenCountByParent.get(node.id);
        if (hiddenCount) {
          const pill = `+${hiddenCount}`;
          ctx.fillStyle = theme.elevated;
          ctx.strokeStyle = theme.borderStrong;
          ctx.lineWidth = 1;
          ctx.fillRect(x + w - 24, y + h - 15, 20, 12);
          ctx.strokeRect(x + w - 24, y + h - 15, 20, 12);
          ctx.fillStyle = theme.ink;
          ctx.textAlign = 'center';
          ctx.textBaseline = 'middle';
          ctx.fillText(pill, x + w - 14, y + h - 9);
        }

        ctx.restore();
      }
    }

    _drawBackgroundGrid(ctx, theme) {
      ctx.save();
      if (this.projection === '3d') {
        // Subtle projected archival reference grid on plane y = 150
        ctx.strokeStyle = theme.border;
        ctx.lineWidth = 0.7;
        ctx.globalAlpha = 0.45;
        for (let gx = -360; gx <= 360; gx += 90) {
          const p1 = this._projectPoint(gx, 150, -240);
          const p2 = this._projectPoint(gx, 150, 240);
          ctx.beginPath();
          ctx.moveTo(p1.sx, p1.sy);
          ctx.lineTo(p2.sx, p2.sy);
          ctx.stroke();
        }
        for (let gz = -240; gz <= 240; gz += 80) {
          const p1 = this._projectPoint(-360, 150, gz);
          const p2 = this._projectPoint(360, 150, gz);
          ctx.beginPath();
          ctx.moveTo(p1.sx, p1.sy);
          ctx.lineTo(p2.sx, p2.sy);
          ctx.stroke();
        }
      } else {
        // Subtle 2D cartographic dot grid
        const step = 32 * this.zoom;
        if (step >= 12) {
          const offsetX = ((this.panX % step) + step) % step;
          const offsetY = ((this.panY % step) + step) % step;
          ctx.fillStyle = theme.borderStrong;
          ctx.globalAlpha = 0.4;
          for (let x = offsetX; x < this.width; x += step) {
            for (let y = offsetY; y < this.height; y += step) {
              ctx.fillRect(x, y, 1.2, 1.2);
            }
          }
        }
      }
      ctx.restore();
    }

    _roundRect(ctx, x, y, w, h, r) {
      ctx.beginPath();
      ctx.moveTo(x + r, y);
      ctx.lineTo(x + w - r, y);
      ctx.quadraticCurveTo(x + w, y, x + w, y + r);
      ctx.lineTo(x + w, y + h - r);
      ctx.quadraticCurveTo(x + w, y + h, x + w - r, y + h);
      ctx.lineTo(x + r, y + h);
      ctx.quadraticCurveTo(x, y + h, x, y + h - r);
      ctx.lineTo(x, y + r);
      ctx.quadraticCurveTo(x, y, x + r, y);
      ctx.closePath();
    }

    _hitTest(mx, my) {
      // Check nodes top-most first (matching 3D draw order)
      const nodesToTest = this.drawOrderNodes || this.projectedNodes;
      for (let i = nodesToTest.length - 1; i >= 0; i--) {
        const pn = nodesToTest[i];
        if (!pn.box) continue;
        if (mx >= pn.box.x && mx <= pn.box.x + pn.box.w && my >= pn.box.y && my <= pn.box.y + pn.box.h) {
          return { kind: 'node', id: pn.node.id, item: pn.node };
        }
      }
      // Check edges near midpoint label or segment
      for (const pe of this.projectedEdges) {
        const distMid = Math.hypot(mx - pe.lx, my - pe.ly);
        if (distMid < 26) {
          return { kind: 'edge', id: pe.edge.id, item: pe.edge };
        }
      }
      return null;
    }

    _bindEvents() {
      const getPos = (e) => {
        const rect = this.canvas.getBoundingClientRect();
        return { x: e.clientX - rect.left, y: e.clientY - rect.top };
      };

      this.canvas.addEventListener('mousedown', (e) => {
        const pos = getPos(e);
        this.isDragging = true;
        this.dragMoved = false;
        this.lastX = pos.x;
        this.lastY = pos.y;
      });

      window.addEventListener('mousemove', (e) => {
        const rect = this.canvas.getBoundingClientRect();
        const pos = { x: e.clientX - rect.left, y: e.clientY - rect.top };

        if (this.isDragging) {
          const dx = pos.x - this.lastX;
          const dy = pos.y - this.lastY;
          if (Math.hypot(dx, dy) > 2) this.dragMoved = true;
          this.lastX = pos.x;
          this.lastY = pos.y;

          if (this.projection === '3d') {
            this.yaw += dx * 0.007;
            this.pitch = Math.max(-1.1, Math.min(1.1, this.pitch + dy * 0.007));
          } else {
            this.panX += dx;
            this.panY += dy;
          }
          this.render();
          return;
        }

        if (
          rect.width > 0 &&
          rect.height > 0 &&
          e.target === this.canvas &&
          pos.x >= 0 &&
          pos.y >= 0 &&
          pos.x <= this.width &&
          pos.y <= this.height
        ) {
          const hit = this._hitTest(pos.x, pos.y);
          const changed =
            (hit && !this.hovered) ||
            (!hit && this.hovered) ||
            (hit && this.hovered && (hit.id !== this.hovered.id || hit.kind !== this.hovered.kind));

          this.hovered = hit;
          this.canvas.style.cursor = hit ? 'pointer' : 'grab';
          this.onHover(hit, pos.x, pos.y);
          if (changed) this.render();
        }
      });

      window.addEventListener('mouseup', (e) => {
        if (!this.isDragging) return;
        const wasMoved = this.dragMoved;
        this.isDragging = false;
        if (!wasMoved) {
          const pos = getPos(e);
          if (pos.x >= 0 && pos.y >= 0 && pos.x <= this.width && pos.y <= this.height) {
            const hit = this._hitTest(pos.x, pos.y);
            if (hit) {
              this.selected = { kind: hit.kind, id: hit.id };
              this.onSelect(this.selected);
            } else {
              this.selected = null;
              this.onSelect(null);
            }
            this.render();
          }
        }
      });

      this.canvas.addEventListener('dblclick', (e) => {
        const pos = getPos(e);
        const hit = this._hitTest(pos.x, pos.y);
        if (hit && hit.kind === 'node') {
          if (this.collapsedNodes.has(hit.id)) {
            this.collapsedNodes.delete(hit.id);
          } else {
            this.collapsedNodes.add(hit.id);
          }
          this.render();
        }
      });

      this.canvas.addEventListener(
        'wheel',
        (e) => {
          e.preventDefault();
          const factor = e.deltaY < 0 ? 1.1 : 0.91;
          this.zoomBy(factor);
        },
        { passive: false }
      );

      this.canvas.addEventListener('mouseleave', () => {
        if (!this.isDragging) {
          this.hovered = null;
          this.onHover(null, 0, 0);
          this.render();
        }
      });

      window.addEventListener('resize', () => this.resize());
    }
  }

  global.NosihGraph = NosihGraph;
})(window);
