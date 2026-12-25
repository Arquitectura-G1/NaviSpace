// El proyecto no usa jsdom. Aquí hay un navegador y un mapa falsos, solo con lo que usa CampusMap.
import { vi } from 'vitest';

type Handler = (event: object) => void;

/** Elemento HTML falso */
export class FakeNode {
  nodeType = 1;
  namespaceURI = 'http://www.w3.org/1999/xhtml';
  ownerDocument: unknown = globalThis.document;
  style = {};
  nodeValue = '';
  children: FakeNode[] = [];
  clickHandlers: Handler[] = [];
  tagName: string;

  constructor(public nodeName: string) {
    this.tagName = nodeName;
  }

  get textContent(): string {
    return this.nodeValue + this.children.map((child) => child.textContent).join('');
  }
  set textContent(text: string) {
    this.children = [];
    this.nodeValue = text;
  }
  setAttribute() {}
  addEventListener(type: string, handler: Handler) {
    if (type === 'click') this.clickHandlers.push(handler);
  }
  appendChild(child: FakeNode) {
    this.children.push(child);
  }
  insertBefore(child: FakeNode, next: FakeNode) {
    this.children.splice(this.children.indexOf(next), 0, child);
  }
  removeChild(child: FakeNode) {
    this.children = this.children.filter((item) => item !== child);
  }
  find(name: string): FakeNode | undefined {
    return this.nodeName === name ? this : this.children.map((child) => child.find(name)).find(Boolean);
  }
}

/** Mapa falso: guarda lo que CampusMap le manda a dibujar*/
export class FakeMap {
  static all: FakeMap[] = [];
  removed = false;
  selected: { id: string }[] = [];
  data: Record<string, unknown> = {};
  handlers: Record<string, Handler> = {};
  fitBounds = vi.fn();
  setFeatureState = vi.fn();
  addControl = vi.fn();

  constructor(public options: { style: { sources: Record<string, any>; layers: any[] } }) {
    FakeMap.all.push(this);
  }
  on(type: string, handler: Handler) {
    this.handlers[type] = handler;
  }
  getSource(id: string) {
    return { setData: (data: unknown) => (this.data[id] = data) };
  }
  queryRenderedFeatures() {
    return this.selected;
  }
  remove() {
    this.removed = true;
  }
}

const document = Object.assign(new FakeNode('#document'), {
  nodeType: 9,
  createElement: (name: string) => new FakeNode(name),
  createTextNode: (text: string) => Object.assign(new FakeNode('#text'), { nodeType: 3, nodeValue: text }),
});
const window = { document, HTMLIFrameElement: class {} };
Object.assign(document, { defaultView: window });
Object.assign(globalThis, { document, window, IS_REACT_ACT_ENVIRONMENT: true });
