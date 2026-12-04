/**
 * @file NOSIH UI Accessibility & Keyboard Navigation Module (WCAG 2.1 AA)
 *
 * Provides:
 *  - WAI-ARIA roving tabindex arrow-key navigation across `role="tablist"` tabs
 *  - Modal Tab focus trapping and Escape-key dismissal
 *  - Unified polite ARIA live-region announcements reusing `#sr-announcer`
 */
(function initNosihA11y() {
  'use strict';

  /**
   * Returns the single polite ARIA live region for screen-reader announcements.
   * @returns {HTMLElement}
   */
  function ensureLiveRegion() {
    let region = document.getElementById('sr-announcer') || document.getElementById('nosih-a11y-announcer');
    if (!region) {
      region = document.createElement('div');
      region.id = 'sr-announcer';
      region.setAttribute('role', 'status');
      region.setAttribute('aria-live', 'polite');
      region.setAttribute('aria-atomic', 'true');
      region.className = 'sr-only';
      document.body.appendChild(region);
    }
    return region;
  }

  /**
   * Announces a short status update to assistive technologies.
   * @param {string} message
   */
  function announce(message) {
    if (!message) return;
    const region = ensureLiveRegion();
    region.textContent = '';
    window.requestAnimationFrame(() => {
      region.textContent = String(message);
    });
  }

  /**
   * Wires WAI-ARIA roving tabindex and Arrow/Home/End keys on all tablists.
   */
  function wireTablistKeyboardNav() {
    const tablists = document.querySelectorAll('[role="tablist"]');
    tablists.forEach((tablist) => {
      const initTabs = Array.from(tablist.querySelectorAll('[role="tab"]'));
      initTabs.forEach((tab, idx) => {
        const selected = tab.getAttribute('aria-selected') === 'true' || idx === 0;
        tab.setAttribute('tabindex', selected ? '0' : '-1');
      });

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
          tabs.forEach((t, i) => t.setAttribute('tabindex', i === nextIndex ? '0' : '-1'));
          const target = tabs[nextIndex];
          target.focus();
          target.click();
          announce(`Switched to ${target.textContent.trim()}`);
        }
      });
    });
  }

  /**
   * Traps Tab focus inside open modal dialogs and supports Escape dismissal.
   */
  function wireModalKeyboardControls() {
    document.addEventListener('keydown', (event) => {
      const openModal = document.querySelector(
        '[role="dialog"]:not(.hidden):not([hidden]), .modal.open, .drawer.open'
      );
      if (!openModal) return;

      if (event.key === 'Escape') {
        const closeBtn = openModal.querySelector('[data-close]:not(.hidden), .modal-close, .close-btn');
        if (closeBtn) {
          closeBtn.click();
          announce('Dialog closed');
        }
        return;
      }

      if (event.key === 'Tab') {
        const focusables = Array.from(
          openModal.querySelectorAll(
            'a[href], button:not([disabled]):not(.hidden), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])'
          )
        ).filter((el) => el.offsetParent !== null);
        if (!focusables.length) return;
        const first = focusables[0];
        const last = focusables[focusables.length - 1];
        if (event.shiftKey && document.activeElement === first) {
          event.preventDefault();
          last.focus();
        } else if (!event.shiftKey && document.activeElement === last) {
          event.preventDefault();
          first.focus();
        }
      }
    });
  }

  function bootstrap() {
    ensureLiveRegion();
    wireTablistKeyboardNav();
    wireModalKeyboardControls();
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
