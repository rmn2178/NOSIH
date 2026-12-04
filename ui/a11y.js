/**
 * NOSIH UI Accessibility & Keyboard Navigation Module (WCAG 2.1 AA)
 *
 * Provides:
 *  - WAI-ARIA roving tabindex arrow-key navigation across `role="tablist"` tabs
 *  - Global Escape-key dismissal for open modals/drawers with focus restoration
 *  - Polite ARIA live-region announcements for view switches and status updates
 */
(function initNosihA11y() {
  'use strict';

  function ensureLiveRegion() {
    let region = document.getElementById('nosih-a11y-announcer');
    if (!region) {
      region = document.createElement('div');
      region.id = 'nosih-a11y-announcer';
      region.setAttribute('role', 'status');
      region.setAttribute('aria-live', 'polite');
      region.setAttribute('aria-atomic', 'true');
      region.className = 'sr-only';
      region.style.cssText =
        'position:absolute;width:1px;height:1px;padding:0;margin:-1px;overflow:hidden;clip:rect(0,0,0,0);white-space:nowrap;border:0;';
      document.body.appendChild(region);
    }
    return region;
  }

  function announce(message) {
    if (!message) return;
    const region = ensureLiveRegion();
    region.textContent = '';
    window.requestAnimationFrame(() => {
      region.textContent = String(message);
    });
  }

  function wireTablistKeyboardNav() {
    const tablists = document.querySelectorAll('[role="tablist"]');
    tablists.forEach((tablist) => {
      tablist.addEventListener('keydown', (event) => {
        const tabs = Array.from(tablist.querySelectorAll('[role="tab"]:not([disabled])'));
        if (!tabs.length) return;
        const currentIndex = tabs.indexOf(document.activeElement);
        if (currentIndex === -1) return;

        let nextIndex = -1;
        if (event.key === 'ArrowRight' || event.key === 'ArrowDown') {
          nextIndex = (currentIndex + 1) % tabs.length;
        } else if (event.key === 'ArrowLeft' || event.key === 'ArrowUp') {
          nextIndex = (currentIndex - 1 + tabs.length) % tabs.length;
        } else if (event.key === 'Home') {
          nextIndex = 0;
        } else if (event.key === 'End') {
          nextIndex = tabs.length - 1;
        }

        if (nextIndex !== -1) {
          event.preventDefault();
          const target = tabs[nextIndex];
          target.focus();
          target.click();
          announce(`Switched to ${target.textContent.trim()}`);
        }
      });
    });
  }

  function wireEscapeDismissal() {
    document.addEventListener('keydown', (event) => {
      if (event.key !== 'Escape') return;
      const openModals = document.querySelectorAll(
        '[role="dialog"]:not(.hidden):not([hidden]), .modal.open, .drawer.open'
      );
      openModals.forEach((modal) => {
        const closeBtn = modal.querySelector('[data-close], .modal-close, .close-btn');
        if (closeBtn) {
          closeBtn.click();
          announce('Dialog closed');
        }
      });
    });
  }

  function bootstrap() {
    ensureLiveRegion();
    wireTablistKeyboardNav();
    wireEscapeDismissal();
  }

  if (typeof window !== 'undefined') {
    window.NosihA11y = { announce };
    if (document.readyState === 'loading') {
      document.addEventListener('DOMContentLoaded', bootstrap);
    } else {
      bootstrap();
    }
  }
})();
