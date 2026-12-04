// 권한 메뉴/카드 테스트에 필요한 최소 DOM. 실제 표시 로직을 그대로 실행한다.
class Element {
  constructor(tag = 'div') { this.tagName = tag; this.dataset = {}; this.children = []; this.style = {}; this.hidden = false; this.textContent = ''; }
  setAttribute(key,value) { if(!this.attributes)this.attributes={};this.attributes[key]=value; }
  append(...nodes) { nodes.forEach(node => { node.parent = this; this.children.push(node); }); }
  insertBefore(node, before) { node.parent = this; const i = this.children.indexOf(before); this.children.splice(i < 0 ? this.children.length : i, 0, node); }
  remove() { if (this.parent) this.parent.children.splice(this.parent.children.indexOf(this), 1); this.parent = null; }
  matches(selector) {
    if (selector.startsWith('.')) return this.className === selector.slice(1);
    const match = selector.match(/^\[data-([a-z-]+)(?:="([^"]+)")?\]$/);
    if (!match) return false;
    const key = match[1].replace(/-([a-z])/g, (_, x) => x.toUpperCase());
    return key in this.dataset && (match[2] === undefined || this.dataset[key] === match[2]);
  }
  querySelector(selector) { return this.querySelectorAll(selector)[0] || null; }
  querySelectorAll(selector) { return this.children.flatMap(child => [...(child.matches(selector) ? [child] : []), ...child.querySelectorAll(selector)]); }
  closest(selector) { return this.matches(selector) ? this : this.parent?.closest(selector); }
}
function dom() {
  const document = new Element(); document.createElement = tag => new Element(tag);
  const nav = new Element(); nav.className = 'navigation-links';
  const identity = new Element(); identity.dataset.currentIdentity = ''; nav.append(identity);
  const grid = new Element(); grid.className = 'menu-grid'; document.append(nav, grid);
  return { document, nav, grid };
}
module.exports = { Element, dom };
