This file is a merged representation of a subset of the codebase, containing specifically included files and files not matching ignore patterns, combined into a single document by Repomix.

# File Summary

## Purpose
This file contains a packed representation of a subset of the repository's contents that is considered the most important context.
It is designed to be easily consumable by AI systems for analysis, code review,
or other automated processes.

## File Format
The content is organized as follows:
1. This summary section
2. Repository information
3. Directory structure
4. Repository files (if enabled)
5. Multiple file entries, each consisting of:
  a. A header with the file path (## File: path/to/file)
  b. The full contents of the file in a code block

## Usage Guidelines
- This file should be treated as read-only. Any changes should be made to the
  original repository files, not this packed version.
- When processing this file, use the file path to distinguish
  between different files in the repository.
- Be aware that this file may contain sensitive information. Handle it with
  the same level of security as you would the original repository.

## Notes
- Some files may have been excluded based on .gitignore rules and Repomix's configuration
- Binary files are not included in this packed representation. Please refer to the Repository Structure section for a complete list of file paths, including binary files
- Only files matching these patterns are included: frontend/src/**, frontend/public/**, frontend/package.json, frontend/package-lock.json, frontend/index.html, frontend/README.md, frontend/vite.config.ts, frontend/tsconfig*.json, frontend/.oxlintrc.json
- Files matching these patterns are excluded: **/node_modules/**, **/dist/**, **/.git/**, **/.env
- Files matching patterns in .gitignore are excluded
- Files matching default ignore patterns are excluded
- Files are sorted by Git change count (files with more changes are at the bottom)

# Directory Structure
````
frontend/
  public/
    favicon.svg
    icons.svg
  src/
    assets/
      hero.png
      react.svg
      vite.svg
    components/
      AppShell.tsx
    pages/
      Analytics.tsx
      Dashboard.tsx
      LeadDetail.tsx
      Leads.tsx
      Login.tsx
      Pipeline.tsx
      PlaceholderPage.tsx
      Register.tsx
      WorkspacePage.tsx
    api.ts
    App.css
    App.tsx
    auth.tsx
    index.css
    main.tsx
  .oxlintrc.json
  index.html
  package.json
  README.md
  tsconfig.app.json
  tsconfig.json
  tsconfig.node.json
  vite.config.ts
````

# Files

## File: frontend/public/favicon.svg
````xml
<svg xmlns="http://www.w3.org/2000/svg" width="48" height="46" fill="none" viewBox="0 0 48 46"><path fill="#863bff" d="M25.946 44.938c-.664.845-2.021.375-2.021-.698V33.937a2.26 2.26 0 0 0-2.262-2.262H10.287c-.92 0-1.456-1.04-.92-1.788l7.48-10.471c1.07-1.497 0-3.578-1.842-3.578H1.237c-.92 0-1.456-1.04-.92-1.788L10.013.474c.214-.297.556-.474.92-.474h28.894c.92 0 1.456 1.04.92 1.788l-7.48 10.471c-1.07 1.498 0 3.579 1.842 3.579h11.377c.943 0 1.473 1.088.89 1.83L25.947 44.94z" style="fill:#863bff;fill:color(display-p3 .5252 .23 1);fill-opacity:1"/><mask id="a" width="48" height="46" x="0" y="0" maskUnits="userSpaceOnUse" style="mask-type:alpha"><path fill="#000" d="M25.842 44.938c-.664.844-2.021.375-2.021-.698V33.937a2.26 2.26 0 0 0-2.262-2.262H10.183c-.92 0-1.456-1.04-.92-1.788l7.48-10.471c1.07-1.498 0-3.579-1.842-3.579H1.133c-.92 0-1.456-1.04-.92-1.787L9.91.473c.214-.297.556-.474.92-.474h28.894c.92 0 1.456 1.04.92 1.788l-7.48 10.471c-1.07 1.498 0 3.578 1.842 3.578h11.377c.943 0 1.473 1.088.89 1.832L25.843 44.94z" style="fill:#000;fill-opacity:1"/></mask><g mask="url(#a)"><g filter="url(#b)"><ellipse cx="5.508" cy="14.704" fill="#ede6ff" rx="5.508" ry="14.704" style="fill:#ede6ff;fill:color(display-p3 .9275 .9033 1);fill-opacity:1" transform="matrix(.00324 1 1 -.00324 -4.47 31.516)"/></g><g filter="url(#c)"><ellipse cx="10.399" cy="29.851" fill="#ede6ff" rx="10.399" ry="29.851" style="fill:#ede6ff;fill:color(display-p3 .9275 .9033 1);fill-opacity:1" transform="matrix(.00324 1 1 -.00324 -39.328 7.883)"/></g><g filter="url(#d)"><ellipse cx="5.508" cy="30.487" fill="#7e14ff" rx="5.508" ry="30.487" style="fill:#7e14ff;fill:color(display-p3 .4922 .0767 1);fill-opacity:1" transform="rotate(89.814 -25.913 -14.639)scale(1 -1)"/></g><g filter="url(#e)"><ellipse cx="5.508" cy="30.599" fill="#7e14ff" rx="5.508" ry="30.599" style="fill:#7e14ff;fill:color(display-p3 .4922 .0767 1);fill-opacity:1" transform="rotate(89.814 -32.644 -3.334)scale(1 -1)"/></g><g filter="url(#f)"><ellipse cx="5.508" cy="30.599" fill="#7e14ff" rx="5.508" ry="30.599" style="fill:#7e14ff;fill:color(display-p3 .4922 .0767 1);fill-opacity:1" transform="matrix(.00324 1 1 -.00324 -34.34 30.47)"/></g><g filter="url(#g)"><ellipse cx="14.072" cy="22.078" fill="#ede6ff" rx="14.072" ry="22.078" style="fill:#ede6ff;fill:color(display-p3 .9275 .9033 1);fill-opacity:1" transform="rotate(93.35 24.506 48.493)scale(-1 1)"/></g><g filter="url(#h)"><ellipse cx="3.47" cy="21.501" fill="#7e14ff" rx="3.47" ry="21.501" style="fill:#7e14ff;fill:color(display-p3 .4922 .0767 1);fill-opacity:1" transform="rotate(89.009 28.708 47.59)scale(-1 1)"/></g><g filter="url(#i)"><ellipse cx="3.47" cy="21.501" fill="#7e14ff" rx="3.47" ry="21.501" style="fill:#7e14ff;fill:color(display-p3 .4922 .0767 1);fill-opacity:1" transform="rotate(89.009 28.708 47.59)scale(-1 1)"/></g><g filter="url(#j)"><ellipse cx=".387" cy="8.972" fill="#7e14ff" rx="4.407" ry="29.108" style="fill:#7e14ff;fill:color(display-p3 .4922 .0767 1);fill-opacity:1" transform="rotate(39.51 .387 8.972)"/></g><g filter="url(#k)"><ellipse cx="47.523" cy="-6.092" fill="#7e14ff" rx="4.407" ry="29.108" style="fill:#7e14ff;fill:color(display-p3 .4922 .0767 1);fill-opacity:1" transform="rotate(37.892 47.523 -6.092)"/></g><g filter="url(#l)"><ellipse cx="41.412" cy="6.333" fill="#47bfff" rx="5.971" ry="9.665" style="fill:#47bfff;fill:color(display-p3 .2799 .748 1);fill-opacity:1" transform="rotate(37.892 41.412 6.333)"/></g><g filter="url(#m)"><ellipse cx="-1.879" cy="38.332" fill="#7e14ff" rx="4.407" ry="29.108" style="fill:#7e14ff;fill:color(display-p3 .4922 .0767 1);fill-opacity:1" transform="rotate(37.892 -1.88 38.332)"/></g><g filter="url(#n)"><ellipse cx="-1.879" cy="38.332" fill="#7e14ff" rx="4.407" ry="29.108" style="fill:#7e14ff;fill:color(display-p3 .4922 .0767 1);fill-opacity:1" transform="rotate(37.892 -1.88 38.332)"/></g><g filter="url(#o)"><ellipse cx="35.651" cy="29.907" fill="#7e14ff" rx="4.407" ry="29.108" style="fill:#7e14ff;fill:color(display-p3 .4922 .0767 1);fill-opacity:1" transform="rotate(37.892 35.651 29.907)"/></g><g filter="url(#p)"><ellipse cx="38.418" cy="32.4" fill="#47bfff" rx="5.971" ry="15.297" style="fill:#47bfff;fill:color(display-p3 .2799 .748 1);fill-opacity:1" transform="rotate(37.892 38.418 32.4)"/></g></g><defs><filter id="b" width="60.045" height="41.654" x="-19.77" y="16.149" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17158" stdDeviation="7.659"/></filter><filter id="c" width="90.34" height="51.437" x="-54.613" y="-7.533" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17158" stdDeviation="7.659"/></filter><filter id="d" width="79.355" height="29.4" x="-49.64" y="2.03" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17158" stdDeviation="4.596"/></filter><filter id="e" width="79.579" height="29.4" x="-45.045" y="20.029" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17158" stdDeviation="4.596"/></filter><filter id="f" width="79.579" height="29.4" x="-43.513" y="21.178" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17158" stdDeviation="4.596"/></filter><filter id="g" width="74.749" height="58.852" x="15.756" y="-17.901" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17158" stdDeviation="7.659"/></filter><filter id="h" width="61.377" height="25.362" x="23.548" y="2.284" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17158" stdDeviation="4.596"/></filter><filter id="i" width="61.377" height="25.362" x="23.548" y="2.284" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17158" stdDeviation="4.596"/></filter><filter id="j" width="56.045" height="63.649" x="-27.636" y="-22.853" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17158" stdDeviation="4.596"/></filter><filter id="k" width="54.814" height="64.646" x="20.116" y="-38.415" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17158" stdDeviation="4.596"/></filter><filter id="l" width="33.541" height="35.313" x="24.641" y="-11.323" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17158" stdDeviation="4.596"/></filter><filter id="m" width="54.814" height="64.646" x="-29.286" y="6.009" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17158" stdDeviation="4.596"/></filter><filter id="n" width="54.814" height="64.646" x="-29.286" y="6.009" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17158" stdDeviation="4.596"/></filter><filter id="o" width="54.814" height="64.646" x="8.244" y="-2.416" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17158" stdDeviation="4.596"/></filter><filter id="p" width="39.409" height="43.623" x="18.713" y="10.588" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17158" stdDeviation="4.596"/></filter></defs></svg>
````

## File: frontend/public/icons.svg
````xml
<svg xmlns="http://www.w3.org/2000/svg">
  <symbol id="bluesky-icon" viewBox="0 0 16 17">
    <g clip-path="url(#bluesky-clip)"><path fill="#08060d" d="M7.75 7.735c-.693-1.348-2.58-3.86-4.334-5.097-1.68-1.187-2.32-.981-2.74-.79C.188 2.065.1 2.812.1 3.251s.241 3.602.398 4.13c.52 1.744 2.367 2.333 4.07 2.145-2.495.37-4.71 1.278-1.805 4.512 3.196 3.309 4.38-.71 4.987-2.746.608 2.036 1.307 5.91 4.93 2.746 2.72-2.746.747-4.143-1.747-4.512 1.702.189 3.55-.4 4.07-2.145.156-.528.397-3.691.397-4.13s-.088-1.186-.575-1.406c-.42-.19-1.06-.395-2.741.79-1.755 1.24-3.64 3.752-4.334 5.099"/></g>
    <defs><clipPath id="bluesky-clip"><path fill="#fff" d="M.1.85h15.3v15.3H.1z"/></clipPath></defs>
  </symbol>
  <symbol id="discord-icon" viewBox="0 0 20 19">
    <path fill="#08060d" d="M16.224 3.768a14.5 14.5 0 0 0-3.67-1.153c-.158.286-.343.67-.47.976a13.5 13.5 0 0 0-4.067 0c-.128-.306-.317-.69-.476-.976A14.4 14.4 0 0 0 3.868 3.77C1.546 7.28.916 10.703 1.231 14.077a14.7 14.7 0 0 0 4.5 2.306q.545-.748.965-1.587a9.5 9.5 0 0 1-1.518-.74q.191-.14.372-.293c2.927 1.369 6.107 1.369 8.999 0q.183.152.372.294-.723.437-1.52.74.418.838.963 1.588a14.6 14.6 0 0 0 4.504-2.308c.37-3.911-.63-7.302-2.644-10.309m-9.13 8.234c-.878 0-1.599-.82-1.599-1.82 0-.998.705-1.82 1.6-1.82.894 0 1.614.82 1.599 1.82.001 1-.705 1.82-1.6 1.82m5.91 0c-.878 0-1.599-.82-1.599-1.82 0-.998.705-1.82 1.6-1.82.893 0 1.614.82 1.599 1.82 0 1-.706 1.82-1.6 1.82"/>
  </symbol>
  <symbol id="documentation-icon" viewBox="0 0 21 20">
    <path fill="none" stroke="#aa3bff" stroke-linecap="round" stroke-linejoin="round" stroke-width="1.35" d="m15.5 13.333 1.533 1.322c.645.555.967.833.967 1.178s-.322.623-.967 1.179L15.5 18.333m-3.333-5-1.534 1.322c-.644.555-.966.833-.966 1.178s.322.623.966 1.179l1.534 1.321"/>
    <path fill="none" stroke="#aa3bff" stroke-linecap="round" stroke-linejoin="round" stroke-width="1.35" d="M17.167 10.836v-4.32c0-1.41 0-2.117-.224-2.68-.359-.906-1.118-1.621-2.08-1.96-.599-.21-1.349-.21-2.848-.21-2.623 0-3.935 0-4.983.369-1.684.591-3.013 1.842-3.641 3.428C3 6.449 3 7.684 3 10.154v2.122c0 2.558 0 3.838.706 4.726q.306.383.713.671c.76.536 1.79.64 3.581.66"/>
    <path fill="none" stroke="#aa3bff" stroke-linecap="round" stroke-linejoin="round" stroke-width="1.35" d="M3 10a2.78 2.78 0 0 1 2.778-2.778c.555 0 1.209.097 1.748-.047.48-.129.854-.503.982-.982.145-.54.048-1.194.048-1.749a2.78 2.78 0 0 1 2.777-2.777"/>
  </symbol>
  <symbol id="github-icon" viewBox="0 0 19 19">
    <path fill="#08060d" fill-rule="evenodd" d="M9.356 1.85C5.05 1.85 1.57 5.356 1.57 9.694a7.84 7.84 0 0 0 5.324 7.44c.387.079.528-.168.528-.376 0-.182-.013-.805-.013-1.454-2.165.467-2.616-.935-2.616-.935-.349-.91-.864-1.143-.864-1.143-.71-.48.051-.48.051-.48.787.051 1.2.805 1.2.805.695 1.194 1.817.857 2.268.649.064-.507.27-.857.49-1.052-1.728-.182-3.545-.857-3.545-3.87 0-.857.31-1.558.8-2.104-.078-.195-.349-1 .077-2.078 0 0 .657-.208 2.14.805a7.5 7.5 0 0 1 1.946-.26c.657 0 1.328.092 1.946.26 1.483-1.013 2.14-.805 2.14-.805.426 1.078.155 1.883.078 2.078.502.546.799 1.247.799 2.104 0 3.013-1.818 3.675-3.558 3.87.284.247.528.714.528 1.454 0 1.052-.012 1.896-.012 2.156 0 .208.142.455.528.377a7.84 7.84 0 0 0 5.324-7.441c.013-4.338-3.48-7.844-7.773-7.844" clip-rule="evenodd"/>
  </symbol>
  <symbol id="social-icon" viewBox="0 0 20 20">
    <path fill="none" stroke="#aa3bff" stroke-linecap="round" stroke-linejoin="round" stroke-width="1.35" d="M12.5 6.667a4.167 4.167 0 1 0-8.334 0 4.167 4.167 0 0 0 8.334 0"/>
    <path fill="none" stroke="#aa3bff" stroke-linecap="round" stroke-linejoin="round" stroke-width="1.35" d="M2.5 16.667a5.833 5.833 0 0 1 8.75-5.053m3.837.474.513 1.035c.07.144.257.282.414.309l.93.155c.596.1.736.536.307.965l-.723.73a.64.64 0 0 0-.152.531l.207.903c.164.715-.213.991-.84.618l-.872-.52a.63.63 0 0 0-.577 0l-.872.52c-.624.373-1.003.094-.84-.618l.207-.903a.64.64 0 0 0-.152-.532l-.723-.729c-.426-.43-.289-.864.306-.964l.93-.156a.64.64 0 0 0 .412-.31l.513-1.034c.28-.562.735-.562 1.012 0"/>
  </symbol>
  <symbol id="x-icon" viewBox="0 0 19 19">
    <path fill="#08060d" fill-rule="evenodd" d="M1.893 1.98c.052.072 1.245 1.769 2.653 3.77l2.892 4.114c.183.261.333.48.333.486s-.068.089-.152.183l-.522.593-.765.867-3.597 4.087c-.375.426-.734.834-.798.905a1 1 0 0 0-.118.148c0 .01.236.017.664.017h.663l.729-.83c.4-.457.796-.906.879-.999a692 692 0 0 0 1.794-2.038c.034-.037.301-.34.594-.675l.551-.624.345-.392a7 7 0 0 1 .34-.374c.006 0 .93 1.306 2.052 2.903l2.084 2.965.045.063h2.275c1.87 0 2.273-.003 2.266-.021-.008-.02-1.098-1.572-3.894-5.547-2.013-2.862-2.28-3.246-2.273-3.266.008-.019.282-.332 2.085-2.38l2-2.274 1.567-1.782c.022-.028-.016-.03-.65-.03h-.674l-.3.342a871 871 0 0 1-1.782 2.025c-.067.075-.405.458-.75.852a100 100 0 0 1-.803.91c-.148.172-.299.344-.99 1.127-.304.343-.32.358-.345.327-.015-.019-.904-1.282-1.976-2.808L6.365 1.85H1.8zm1.782.91 8.078 11.294c.772 1.08 1.413 1.973 1.425 1.984.016.017.241.02 1.05.017l1.03-.004-2.694-3.766L7.796 5.75 5.722 2.852l-1.039-.004-1.039-.004z" clip-rule="evenodd"/>
  </symbol>
</svg>
````

## File: frontend/src/assets/react.svg
````xml
<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" aria-hidden="true" role="img" class="iconify iconify--logos" width="35.93" height="32" preserveAspectRatio="xMidYMid meet" viewBox="0 0 256 228"><path fill="#00D8FF" d="M210.483 73.824a171.49 171.49 0 0 0-8.24-2.597c.465-1.9.893-3.777 1.273-5.621c6.238-30.281 2.16-54.676-11.769-62.708c-13.355-7.7-35.196.329-57.254 19.526a171.23 171.23 0 0 0-6.375 5.848a155.866 155.866 0 0 0-4.241-3.917C100.759 3.829 77.587-4.822 63.673 3.233C50.33 10.957 46.379 33.89 51.995 62.588a170.974 170.974 0 0 0 1.892 8.48c-3.28.932-6.445 1.924-9.474 2.98C17.309 83.498 0 98.307 0 113.668c0 15.865 18.582 31.778 46.812 41.427a145.52 145.52 0 0 0 6.921 2.165a167.467 167.467 0 0 0-2.01 9.138c-5.354 28.2-1.173 50.591 12.134 58.266c13.744 7.926 36.812-.22 59.273-19.855a145.567 145.567 0 0 0 5.342-4.923a168.064 168.064 0 0 0 6.92 6.314c21.758 18.722 43.246 26.282 56.54 18.586c13.731-7.949 18.194-32.003 12.4-61.268a145.016 145.016 0 0 0-1.535-6.842c1.62-.48 3.21-.974 4.76-1.488c29.348-9.723 48.443-25.443 48.443-41.52c0-15.417-17.868-30.326-45.517-39.844Zm-6.365 70.984c-1.4.463-2.836.91-4.3 1.345c-3.24-10.257-7.612-21.163-12.963-32.432c5.106-11 9.31-21.767 12.459-31.957c2.619.758 5.16 1.557 7.61 2.4c23.69 8.156 38.14 20.213 38.14 29.504c0 9.896-15.606 22.743-40.946 31.14Zm-10.514 20.834c2.562 12.94 2.927 24.64 1.23 33.787c-1.524 8.219-4.59 13.698-8.382 15.893c-8.067 4.67-25.32-1.4-43.927-17.412a156.726 156.726 0 0 1-6.437-5.87c7.214-7.889 14.423-17.06 21.459-27.246c12.376-1.098 24.068-2.894 34.671-5.345a134.17 134.17 0 0 1 1.386 6.193ZM87.276 214.515c-7.882 2.783-14.16 2.863-17.955.675c-8.075-4.657-11.432-22.636-6.853-46.752a156.923 156.923 0 0 1 1.869-8.499c10.486 2.32 22.093 3.988 34.498 4.994c7.084 9.967 14.501 19.128 21.976 27.15a134.668 134.668 0 0 1-4.877 4.492c-9.933 8.682-19.886 14.842-28.658 17.94ZM50.35 144.747c-12.483-4.267-22.792-9.812-29.858-15.863c-6.35-5.437-9.555-10.836-9.555-15.216c0-9.322 13.897-21.212 37.076-29.293c2.813-.98 5.757-1.905 8.812-2.773c3.204 10.42 7.406 21.315 12.477 32.332c-5.137 11.18-9.399 22.249-12.634 32.792a134.718 134.718 0 0 1-6.318-1.979Zm12.378-84.26c-4.811-24.587-1.616-43.134 6.425-47.789c8.564-4.958 27.502 2.111 47.463 19.835a144.318 144.318 0 0 1 3.841 3.545c-7.438 7.987-14.787 17.08-21.808 26.988c-12.04 1.116-23.565 2.908-34.161 5.309a160.342 160.342 0 0 1-1.76-7.887Zm110.427 27.268a347.8 347.8 0 0 0-7.785-12.803c8.168 1.033 15.994 2.404 23.343 4.08c-2.206 7.072-4.956 14.465-8.193 22.045a381.151 381.151 0 0 0-7.365-13.322Zm-45.032-43.861c5.044 5.465 10.096 11.566 15.065 18.186a322.04 322.04 0 0 0-30.257-.006c4.974-6.559 10.069-12.652 15.192-18.18ZM82.802 87.83a323.167 323.167 0 0 0-7.227 13.238c-3.184-7.553-5.909-14.98-8.134-22.152c7.304-1.634 15.093-2.97 23.209-3.984a321.524 321.524 0 0 0-7.848 12.897Zm8.081 65.352c-8.385-.936-16.291-2.203-23.593-3.793c2.26-7.3 5.045-14.885 8.298-22.6a321.187 321.187 0 0 0 7.257 13.246c2.594 4.48 5.28 8.868 8.038 13.147Zm37.542 31.03c-5.184-5.592-10.354-11.779-15.403-18.433c4.902.192 9.899.29 14.978.29c5.218 0 10.376-.117 15.453-.343c-4.985 6.774-10.018 12.97-15.028 18.486Zm52.198-57.817c3.422 7.8 6.306 15.345 8.596 22.52c-7.422 1.694-15.436 3.058-23.88 4.071a382.417 382.417 0 0 0 7.859-13.026a347.403 347.403 0 0 0 7.425-13.565Zm-16.898 8.101a358.557 358.557 0 0 1-12.281 19.815a329.4 329.4 0 0 1-23.444.823c-7.967 0-15.716-.248-23.178-.732a310.202 310.202 0 0 1-12.513-19.846h.001a307.41 307.41 0 0 1-10.923-20.627a310.278 310.278 0 0 1 10.89-20.637l-.001.001a307.318 307.318 0 0 1 12.413-19.761c7.613-.576 15.42-.876 23.31-.876H128c7.926 0 15.743.303 23.354.883a329.357 329.357 0 0 1 12.335 19.695a358.489 358.489 0 0 1 11.036 20.54a329.472 329.472 0 0 1-11 20.722Zm22.56-122.124c8.572 4.944 11.906 24.881 6.52 51.026c-.344 1.668-.73 3.367-1.15 5.09c-10.622-2.452-22.155-4.275-34.23-5.408c-7.034-10.017-14.323-19.124-21.64-27.008a160.789 160.789 0 0 1 5.888-5.4c18.9-16.447 36.564-22.941 44.612-18.3ZM128 90.808c12.625 0 22.86 10.235 22.86 22.86s-10.235 22.86-22.86 22.86s-22.86-10.235-22.86-22.86s10.235-22.86 22.86-22.86Z"></path></svg>
````

## File: frontend/src/assets/vite.svg
````xml
<svg xmlns="http://www.w3.org/2000/svg" width="77" height="47" fill="none" aria-labelledby="vite-logo-title" viewBox="0 0 77 47"><title id="vite-logo-title">Vite</title><style>.parenthesis{fill:#000}@media (prefers-color-scheme:dark){.parenthesis{fill:#fff}}</style><path fill="#9135ff" d="M40.151 45.71c-.663.844-2.02.374-2.02-.699V34.708a2.26 2.26 0 0 0-2.262-2.262H24.493c-.92 0-1.457-1.04-.92-1.788l7.479-10.471c1.07-1.498 0-3.578-1.842-3.578H15.443c-.92 0-1.456-1.04-.92-1.788l9.696-13.576c.213-.297.556-.474.92-.474h28.894c.92 0 1.456 1.04.92 1.788l-7.48 10.472c-1.07 1.497 0 3.578 1.842 3.578h11.376c.944 0 1.474 1.087.89 1.83L40.153 45.712z"/><mask id="a" width="48" height="47" x="14" y="0" maskUnits="userSpaceOnUse" style="mask-type:alpha"><path fill="#000" d="M40.047 45.71c-.663.843-2.02.374-2.02-.699V34.708a2.26 2.26 0 0 0-2.262-2.262H24.389c-.92 0-1.457-1.04-.92-1.788l7.479-10.472c1.07-1.497 0-3.578-1.842-3.578H15.34c-.92 0-1.456-1.04-.92-1.788l9.696-13.575c.213-.297.556-.474.92-.474H53.93c.92 0 1.456 1.04.92 1.788L47.37 13.03c-1.07 1.498 0 3.578 1.842 3.578h11.376c.944 0 1.474 1.088.89 1.831L40.049 45.712z"/></mask><g mask="url(#a)"><g filter="url(#b)"><ellipse cx="5.508" cy="14.704" fill="#eee6ff" rx="5.508" ry="14.704" transform="rotate(269.814 20.96 11.29)scale(-1 1)"/></g><g filter="url(#c)"><ellipse cx="10.399" cy="29.851" fill="#eee6ff" rx="10.399" ry="29.851" transform="rotate(89.814 -16.902 -8.275)scale(1 -1)"/></g><g filter="url(#d)"><ellipse cx="5.508" cy="30.487" fill="#8900ff" rx="5.508" ry="30.487" transform="rotate(89.814 -19.197 -7.127)scale(1 -1)"/></g><g filter="url(#e)"><ellipse cx="5.508" cy="30.599" fill="#8900ff" rx="5.508" ry="30.599" transform="rotate(89.814 -25.928 4.177)scale(1 -1)"/></g><g filter="url(#f)"><ellipse cx="5.508" cy="30.599" fill="#8900ff" rx="5.508" ry="30.599" transform="rotate(89.814 -25.738 5.52)scale(1 -1)"/></g><g filter="url(#g)"><ellipse cx="14.072" cy="22.078" fill="#eee6ff" rx="14.072" ry="22.078" transform="rotate(93.35 31.245 55.578)scale(-1 1)"/></g><g filter="url(#h)"><ellipse cx="3.47" cy="21.501" fill="#8900ff" rx="3.47" ry="21.501" transform="rotate(89.009 35.419 55.202)scale(-1 1)"/></g><g filter="url(#i)"><ellipse cx="3.47" cy="21.501" fill="#8900ff" rx="3.47" ry="21.501" transform="rotate(89.009 35.419 55.202)scale(-1 1)"/></g><g filter="url(#j)"><ellipse cx="14.592" cy="9.743" fill="#8900ff" rx="4.407" ry="29.108" transform="rotate(39.51 14.592 9.743)"/></g><g filter="url(#k)"><ellipse cx="61.728" cy="-5.321" fill="#8900ff" rx="4.407" ry="29.108" transform="rotate(37.892 61.728 -5.32)"/></g><g filter="url(#l)"><ellipse cx="55.618" cy="7.104" fill="#00c2ff" rx="5.971" ry="9.665" transform="rotate(37.892 55.618 7.104)"/></g><g filter="url(#m)"><ellipse cx="12.326" cy="39.103" fill="#8900ff" rx="4.407" ry="29.108" transform="rotate(37.892 12.326 39.103)"/></g><g filter="url(#n)"><ellipse cx="12.326" cy="39.103" fill="#8900ff" rx="4.407" ry="29.108" transform="rotate(37.892 12.326 39.103)"/></g><g filter="url(#o)"><ellipse cx="49.857" cy="30.678" fill="#8900ff" rx="4.407" ry="29.108" transform="rotate(37.892 49.857 30.678)"/></g><g filter="url(#p)"><ellipse cx="52.623" cy="33.171" fill="#00c2ff" rx="5.971" ry="15.297" transform="rotate(37.892 52.623 33.17)"/></g></g><path d="M6.919 0c-9.198 13.166-9.252 33.575 0 46.789h6.215c-9.25-13.214-9.196-33.623 0-46.789zm62.424 0h-6.215c9.198 13.166 9.252 33.575 0 46.789h6.215c9.25-13.214 9.196-33.623 0-46.789" class="parenthesis"/><defs><filter id="b" width="60.045" height="41.654" x="-5.564" y="16.92" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17286" stdDeviation="7.659"/></filter><filter id="c" width="90.34" height="51.437" x="-40.407" y="-6.762" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17286" stdDeviation="7.659"/></filter><filter id="d" width="79.355" height="29.4" x="-35.435" y="2.801" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17286" stdDeviation="4.596"/></filter><filter id="e" width="79.579" height="29.4" x="-30.84" y="20.8" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17286" stdDeviation="4.596"/></filter><filter id="f" width="79.579" height="29.4" x="-29.307" y="21.949" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17286" stdDeviation="4.596"/></filter><filter id="g" width="74.749" height="58.852" x="29.961" y="-17.13" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17286" stdDeviation="7.659"/></filter><filter id="h" width="61.377" height="25.362" x="37.754" y="3.055" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17286" stdDeviation="4.596"/></filter><filter id="i" width="61.377" height="25.362" x="37.754" y="3.055" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17286" stdDeviation="4.596"/></filter><filter id="j" width="56.045" height="63.649" x="-13.43" y="-22.082" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17286" stdDeviation="4.596"/></filter><filter id="k" width="54.814" height="64.646" x="34.321" y="-37.644" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17286" stdDeviation="4.596"/></filter><filter id="l" width="33.541" height="35.313" x="38.847" y="-10.552" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17286" stdDeviation="4.596"/></filter><filter id="m" width="54.814" height="64.646" x="-15.081" y="6.78" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17286" stdDeviation="4.596"/></filter><filter id="n" width="54.814" height="64.646" x="-15.081" y="6.78" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17286" stdDeviation="4.596"/></filter><filter id="o" width="54.814" height="64.646" x="22.45" y="-1.645" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17286" stdDeviation="4.596"/></filter><filter id="p" width="39.409" height="43.623" x="32.919" y="11.36" color-interpolation-filters="sRGB" filterUnits="userSpaceOnUse"><feFlood flood-opacity="0" result="BackgroundImageFix"/><feBlend in="SourceGraphic" in2="BackgroundImageFix" result="shape"/><feGaussianBlur result="effect1_foregroundBlur_2002_17286" stdDeviation="4.596"/></filter></defs></svg>
````

## File: frontend/src/components/AppShell.tsx
````typescript
import { useState, type ReactNode } from 'react';
import { Link, NavLink } from 'react-router-dom';
import { useAuth } from '../auth';

export default function AppShell({ children }: { children: ReactNode }) {
  const { user, logout } = useAuth();
  const [mobileOpen, setMobileOpen] = useState(false);
  const nav = [
    ['Dashboard', '/dashboard', 'dashboard'],
    ['Leads', '/leads', 'groups'],
    ['Run Pipeline', '/pipeline', 'rocket_launch'],
    ['Analytics', '/analytics', 'analytics'],
    ['Campaigns', '/campaigns', 'campaign'],
    ['Signals', '/signals', 'sensors'],
    ['Monitoring', '/monitoring', 'monitoring'],
  ] as const;

  return (
    <div className="app-shell">
      <header className="topbar">
        <div className="topbar-inner">
          <Link className="brand" to="/dashboard">
            <span className="brand-mark material-symbols-outlined">radar</span>
            <span>LeadScout-AI</span>
          </Link>
          <nav className="desktop-nav" aria-label="Primary navigation">
            {nav.map(([label, path, icon]) => (
              <NavLink key={path} to={path} className={({ isActive }) => isActive ? 'nav-item active' : 'nav-item'}>
                <span className="material-symbols-outlined">{icon}</span>
                {label}
              </NavLink>
            ))}
          </nav>
          <div className="user-actions">
            <Link to="/settings" className="avatar" title={user?.fullName}>
              {user?.fullName?.split(' ').map((part) => part[0]).join('').slice(0, 2).toUpperCase()}
            </Link>
            <button className="icon-button" type="button" aria-label="Sign out" onClick={logout} title="Sign out">
              <span className="material-symbols-outlined">logout</span>
            </button>
            <button className="icon-button mobile-menu" type="button" aria-label="Toggle menu" onClick={() => setMobileOpen(!mobileOpen)}>
              <span className="material-symbols-outlined">menu</span>
            </button>
          </div>
        </div>
        {mobileOpen && (
          <nav className="mobile-nav" aria-label="Mobile navigation">
            {nav.map(([label, path]) => <NavLink key={path} to={path} onClick={() => setMobileOpen(false)}>{label}</NavLink>)}
          </nav>
        )}
      </header>
      <main className="page-frame">{children}</main>
    </div>
  );
}
````

## File: frontend/src/pages/Analytics.tsx
````typescript
import { useEffect, useState } from 'react';
import api from '../api';
import type { Lead } from './Leads';

export default function Analytics() {
  const [leads, setLeads] = useState<Lead[]>([]);
  useEffect(() => { api.get('/leads').then(({ data }) => setLeads(data)); }, []);
  const hot = leads.filter((lead) => lead.category === 'HOT').length;
  const warm = leads.filter((lead) => lead.category === 'WARM').length;
  const cold = leads.filter((lead) => lead.category === 'COLD').length;
  return (
    <>
      <div className="page-heading"><div><p className="eyebrow">Outreach performance</p><h1>Analytics</h1></div></div>
      <div className="metric-grid"><div className="metric-card"><span className="metric-icon material-symbols-outlined">query_stats</span><div><span>Total leads</span><strong>{leads.length}</strong></div></div><div className="metric-card"><span className="metric-icon material-symbols-outlined">local_fire_department</span><div><span>Hot</span><strong>{hot}</strong></div></div><div className="metric-card"><span className="metric-icon material-symbols-outlined">thermometer</span><div><span>Warm</span><strong>{warm}</strong></div></div><div className="metric-card"><span className="metric-icon material-symbols-outlined">ac_unit</span><div><span>Cold</span><strong>{cold}</strong></div></div></div>
      <section className="panel"><div className="panel-heading"><div><p className="eyebrow">Qualification</p><h2>Lead quality</h2></div></div>{leads.length ? <div className="analytics-bars">{['HOT','WARM','COLD'].map((category) => { const count = leads.filter((lead) => lead.category === category).length; return <div className="analytics-row" key={category}><span>{category}</span><div><i style={{ width: `${leads.length ? count / leads.length * 100 : 0}%` }} /></div><strong>{count}</strong></div>; })}</div> : <div className="empty-state">No analytics data available.</div>}</section>
    </>
  );
}
````

## File: frontend/src/pages/Dashboard.tsx
````typescript
import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ResponsiveContainer, BarChart, Bar, XAxis, YAxis, Tooltip } from 'recharts';
import api from '../api';

type DashboardData = {
  totalCompanies: number; qualifiedLeads: number; hotLeads: number; warmLeads: number;
  coldLeads: number; averageScore: number; industries: Record<string, number>;
};

export default function Dashboard() {
  const [data, setData] = useState<DashboardData | null>(null);
  const [error, setError] = useState('');
  useEffect(() => {
    api.get('/dashboard').then(({ data }) => setData(data)).catch((err) => setError(err?.response?.data?.error || 'Unable to load dashboard'));
  }, []);
  if (error) return <div className="error-state">{error}</div>;
  if (!data) return <div className="loading-state">Loading dashboard...</div>;
  const industryData = Object.entries(data.industries || {}).map(([name, count]) => ({ name, count }));
  return (
    <>
      <div className="page-heading">
        <div><p className="eyebrow">Workspace overview</p><h1>Dashboard</h1></div>
        <Link className="button primary" to="/pipeline"><span className="material-symbols-outlined">rocket_launch</span>Run pipeline</Link>
      </div>
      <div className="metric-grid">
        <Metric label="Discovered companies" value={data.totalCompanies} icon="apartment" />
        <Metric label="Qualified leads" value={data.qualifiedLeads} icon="verified" />
        <Metric label="Average score" value={Math.round(data.averageScore)} icon="speed" />
        <Metric label="Hot leads" value={data.hotLeads} icon="local_fire_department" />
      </div>
      <div className="dashboard-grid">
        <section className="panel">
          <div className="panel-heading"><div><p className="eyebrow">Lead health</p><h2>Qualification distribution</h2></div></div>
          <div className="distribution">
            <Distribution label="Hot" value={data.hotLeads} tone="hot" />
            <Distribution label="Warm" value={data.warmLeads} tone="warm" />
            <Distribution label="Cold" value={data.coldLeads} tone="cold" />
          </div>
        </section>
        <section className="panel">
          <div className="panel-heading"><div><p className="eyebrow">Industries</p><h2>Industry distribution</h2></div></div>
          {industryData.length ? (
            <div className="chart"><ResponsiveContainer width="100%" height="100%">
              <BarChart data={industryData}><XAxis dataKey="name" tick={{ fontSize: 11 }} /><YAxis allowDecimals={false} /><Tooltip /><Bar dataKey="count" fill="#18181b" radius={[4,4,0,0]} /></BarChart>
            </ResponsiveContainer></div>
          ) : <div className="empty-state">No industry data yet. Run a pipeline to discover leads.</div>}
        </section>
      </div>
    </>
  );
}

function Metric({ label, value, icon }: { label: string; value: number; icon: string }) {
  return <article className="metric-card"><span className="metric-icon material-symbols-outlined">{icon}</span><div><span>{label}</span><strong>{value}</strong></div></article>;
}
function Distribution({ label, value, tone }: { label: string; value: number; tone: string }) {
  return <div className="distribution-row"><span className={`dot ${tone}`} /><span>{label}</span><strong>{value}</strong></div>;
}
````

## File: frontend/src/pages/LeadDetail.tsx
````typescript
import { useEffect, useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import api from '../api';
import type { Lead } from './Leads';

export default function LeadDetail() {
  const { id } = useParams();
  const [lead, setLead] = useState<Lead | null>(null);
  const [error, setError] = useState('');
  const [saved, setSaved] = useState('');
  useEffect(() => { api.get(`/leads/${id}`).then(({ data }) => setLead(data)).catch((err) => setError(err?.response?.data?.error || 'Unable to load lead')); }, [id]);
  const updateStatus = async (status: string) => {
    try { const { data } = await api.patch(`/leads/${id}/status`, { status }); setLead(data); setSaved('Status updated'); }
    catch (err: any) { setError(err?.response?.data?.error || 'Unable to update status'); }
  };
  const saveOutreach = async () => {
    if (!lead?.outreach) return;
    try { const { data } = await api.patch(`/leads/${id}/outreach`, lead.outreach); setLead({...lead, outreach: data}); setSaved('Outreach draft saved'); }
    catch (err: any) { setError(err?.response?.data?.error || 'Unable to save draft'); }
  };
  const runAgent = async (agent: 'analysis' | 'strategy' | 'outreach/generate') => {
    if (!lead) return;
    setSaved('');
    setError('');
    try {
      if (agent === 'outreach/generate') {
        const { data } = await api.post(`/leads/${id}/outreach/generate`);
        setLead({...lead, outreach: data});
      } else {
        await api.post(`/leads/${id}/${agent}`);
      }
      setSaved(agent === 'analysis' ? 'Company analysis completed' : agent === 'strategy' ? 'Strategy completed' : 'Outreach draft generated');
    } catch (err: any) {
      setError(err?.response?.data?.error || 'Agent execution failed');
    }
  };
  if (error) return <div className="error-state">{error}</div>;
  if (!lead) return <div className="loading-state">Loading lead...</div>;
  return (
    <>
      <div className="breadcrumb"><Link to="/leads">Leads</Link><span>/</span><span>{lead.companyName}</span></div>
      <div className="page-heading"><div><p className="eyebrow">{lead.domain}</p><h1>{lead.companyName}</h1></div><select value={lead.status} onChange={(e) => updateStatus(e.target.value)}><option>NEW</option><option>CONTACTED</option><option>QUALIFIED</option><option>REJECTED</option></select></div>
      {saved && <div className="success-state">{saved}</div>}
      <div className="detail-grid">
        <section className="panel detail-main">
          <div className="panel-heading"><div><p className="eyebrow">AI analysis</p><h2>Company profile</h2></div><span className={`badge ${lead.category.toLowerCase()}`}>{lead.category}</span></div>
          <div className="button-row" style={{ padding: '12px 0 0' }}>
            <button className="button secondary" type="button" onClick={() => runAgent('analysis')}>Run analysis</button>
            <button className="button secondary" type="button" onClick={() => runAgent('strategy')}>Run strategy</button>
          </div>
          <p className="detail-description">{lead.description || 'No public description was extracted.'}</p>
          <div className="detail-facts"><div><span>Industry</span><strong>{lead.industry || 'Unknown'}</strong></div><div><span>Location</span><strong>{lead.location || 'Unknown'}</strong></div><div><span>Score</span><strong>{lead.score}/100</strong></div></div>
          <h3>Insights</h3><p>{lead.insights}</p>
          <h3>Verified evidence</h3><p>{lead.evidence}</p>{lead.sourceUrl && <a className="source-link" href={lead.sourceUrl} target="_blank" rel="noreferrer">{lead.sourceUrl}</a>}
        </section>
        <aside className="panel outreach-panel">
          <div className="panel-heading"><div><p className="eyebrow">Human review required</p><h2>Outreach draft</h2></div></div>
          {lead.outreach ? <>
            <label>Subject<input value={lead.outreach.subject} onChange={(e) => setLead({...lead, outreach: {...lead.outreach!, subject: e.target.value}})} /></label>
            <label>Email body<textarea rows={13} value={lead.outreach.body} onChange={(e) => setLead({...lead, outreach: {...lead.outreach!, body: e.target.value}})} /></label>
            <div className="button-row"><button className="button secondary" type="button" onClick={saveOutreach}>Save draft</button><button className="button primary" type="button" onClick={() => { if (lead.outreach) api.patch(`/leads/${id}/outreach`, {...lead.outreach, status: 'APPROVED'}).then(({ data }) => setLead({...lead, outreach: data})) }}>Approve</button></div>
            <div className="button-row"><button className="button secondary" type="button" onClick={() => runAgent('outreach/generate')}>Generate with AI</button><button className="button secondary" type="button" onClick={() => { if (lead.outreach) api.patch(`/leads/${id}/outreach`, {...lead.outreach, status: 'REJECTED'}).then(({ data }) => setLead({...lead, outreach: data})) }}>Reject</button></div>
          </> : <div className="empty-state">No outreach draft generated.</div>}
        </aside>
      </div>
    </>
  );
}
````

## File: frontend/src/pages/Leads.tsx
````typescript
import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import api from '../api';

export type Lead = {
  id: number; companyName: string; domain: string; industry?: string; location?: string;
  score: number; category: string; status: string; description?: string; evidence?: string;
  insights?: string; sourceUrl?: string;
  outreach?: { id: number; subject: string; body: string; status: string };
};

export default function Leads() {
  const [leads, setLeads] = useState<Lead[]>([]);
  const [query, setQuery] = useState('');
  const [category, setCategory] = useState('ALL');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  useEffect(() => {
    api.get('/leads').then(({ data }) => setLeads(data)).catch((err) => setError(err?.response?.data?.error || 'Unable to load leads')).finally(() => setLoading(false));
  }, []);
  const filtered = useMemo(() => leads.filter((lead) => {
    const matchesQuery = `${lead.companyName} ${lead.domain} ${lead.industry || ''}`.toLowerCase().includes(query.toLowerCase());
    return matchesQuery && (category === 'ALL' || lead.category === category);
  }), [leads, query, category]);
  const exportCsv = () => window.open(`${import.meta.env.VITE_API_URL || 'http://localhost:8080/api'}/leads/export.csv`, '_blank');
  return (
    <>
      <div className="page-heading"><div><p className="eyebrow">CRM</p><h1>Leads</h1></div><div className="button-row"><button className="button secondary" type="button" onClick={exportCsv}><span className="material-symbols-outlined">download</span>Export CSV</button><Link className="button primary" to="/pipeline"><span className="material-symbols-outlined">add</span>Discover leads</Link></div></div>
      <section className="panel">
        <div className="toolbar">
          <label className="search-box"><span className="material-symbols-outlined">search</span><input value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Search company, domain, industry" /></label>
          <select value={category} onChange={(e) => setCategory(e.target.value)} aria-label="Lead category"><option>ALL</option><option>HOT</option><option>WARM</option><option>COLD</option></select>
        </div>
        {error ? <div className="error-state">{error}</div> : loading ? <div className="loading-state">Loading leads...</div> : filtered.length === 0 ? (
          <div className="empty-state"><span className="material-symbols-outlined">groups</span><h2>No leads found</h2><p>Run a pipeline with a target URL or configure a Serper API key for discovery.</p><Link className="button primary" to="/pipeline">Run pipeline</Link></div>
        ) : (
          <div className="table-wrap"><table><thead><tr><th>Company</th><th>Industry</th><th>Location</th><th>Score</th><th>Category</th><th>Status</th><th /></tr></thead><tbody>
            {filtered.map((lead) => <tr key={lead.id}><td><Link className="company-link" to={`/leads/${lead.id}`}><strong>{lead.companyName}</strong><span>{lead.domain}</span></Link></td><td>{lead.industry || 'Unknown'}</td><td>{lead.location || 'Unknown'}</td><td><span className="score"><strong>{lead.score}</strong>/100</span></td><td><span className={`badge ${lead.category.toLowerCase()}`}>{lead.category}</span></td><td>{lead.status}</td><td><Link className="icon-button" to={`/leads/${lead.id}`}><span className="material-symbols-outlined">chevron_right</span></Link></td></tr>)}
          </tbody></table></div>
        )}
      </section>
    </>
  );
}
````

## File: frontend/src/pages/Login.tsx
````typescript
import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../auth';

export default function Login() {
  const { login } = useAuth();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setLoading(true); setError('');
    try { await login(email, password); }
    catch (err: any) { setError(err?.response?.data?.error || 'Unable to sign in'); }
    finally { setLoading(false); }
  };
  return (
    <main className="auth-page">
      <div className="auth-card">
        <header className="auth-header">
          <span className="brand-mark material-symbols-outlined">radar</span>
          <h1>Sign in to LeadScout-AI</h1>
          <p>Access your local B2B lead intelligence workspace.</p>
        </header>
        <form className="form-stack" onSubmit={submit}>
          {error && <div className="error-state">{error}</div>}
          <label>Email<input type="email" value={email} onChange={(e) => setEmail(e.target.value)} placeholder="maya.lin@leadscout.local" required /></label>
          <label>Password<input type="password" value={password} onChange={(e) => setPassword(e.target.value)} placeholder="Enter your password" required /></label>
          <button className="button primary" type="submit" disabled={loading}>{loading ? 'Signing in...' : 'Sign in'}</button>
        </form>
        <footer className="auth-footer">New to LeadScout-AI? <Link to="/register">Create an account</Link></footer>
      </div>
    </main>
  );
}
````

## File: frontend/src/pages/Pipeline.tsx
````typescript
import { useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import api from '../api';

export default function Pipeline() {
  const navigate = useNavigate();
  const [form, setForm] = useState({ query: '', industry: '', location: '', targetUrl: '' });
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const submit = async (event: FormEvent) => {
    event.preventDefault(); setLoading(true); setError('');
    try {
      await api.post('/pipeline/run', form);
      navigate('/leads');
    } catch (err: any) { setError(err?.response?.data?.error || 'Pipeline execution failed'); }
    finally { setLoading(false); }
  };
  return (
    <>
      <div className="page-heading"><div><p className="eyebrow">CRM & Pipeline</p><h1>Run lead discovery</h1></div></div>
      <div className="pipeline-layout">
        <section className="panel">
          <div className="panel-heading"><div><p className="eyebrow">Discovery criteria</p><h2>Search parameters</h2></div></div>
          <form className="form-stack pipeline-form" onSubmit={submit}>
            {error && <div className="error-state">{error}</div>}
            <label>Search query<textarea value={form.query} onChange={(e) => setForm({...form, query: e.target.value})} placeholder="Cold chain logistics companies in the Midwest" required /></label>
            <div className="form-grid"><label>Industry<input value={form.industry} onChange={(e) => setForm({...form, industry: e.target.value})} placeholder="Logistics" /></label><label>Location<input value={form.location} onChange={(e) => setForm({...form, location: e.target.value})} placeholder="United States" /></label></div>
            <label>Target company URL (optional)<input type="url" value={form.targetUrl} onChange={(e) => setForm({...form, targetUrl: e.target.value})} placeholder="https://example.com" /></label>
            <button className="button primary" type="submit" disabled={loading}><span className="material-symbols-outlined">{loading ? 'progress_activity' : 'rocket_launch'}</span>{loading ? 'Running pipeline...' : 'Run pipeline'}</button>
          </form>
        </section>
        <aside className="panel process-panel"><p className="eyebrow">Agent workflow</p><h2>Execution plan</h2>{['Discovery','Website research','Evidence extraction','Lead scoring','Outreach draft'].map((step, index) => <div className="process-step" key={step}><span>{index + 1}</span><div><strong>{step}</strong><p>{index === 0 ? 'Search configured sources' : index === 4 ? 'Human approval required' : 'Store grounded evidence'}</p></div></div>)}</aside>
      </div>
    </>
  );
}
````

## File: frontend/src/pages/PlaceholderPage.tsx
````typescript
export default function PlaceholderPage({ title, icon }: { title: string; icon: string }) {
  return (
    <>
      <div className="page-heading"><div><p className="eyebrow">LeadScout-AI</p><h1>{title}</h1></div></div>
      <section className="panel"><div className="empty-state"><span className="material-symbols-outlined">{icon}</span><h2>{title} workspace</h2><p>This connected workspace is ready for the next integration. Core lead and pipeline data remains available through the dashboard.</p></div></section>
    </>
  );
}
````

## File: frontend/src/pages/Register.tsx
````typescript
import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../auth';

export default function Register() {
  const { register } = useAuth();
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (password !== confirm) { setError('Passwords do not match'); return; }
    setLoading(true); setError('');
    try { await register(fullName, email, password); }
    catch (err: any) { setError(err?.response?.data?.error || 'Unable to create account'); }
    finally { setLoading(false); }
  };
  return (
    <main className="auth-page">
      <div className="auth-card">
        <header className="auth-header">
          <span className="brand-mark material-symbols-outlined">radar</span>
          <h1>Create workspace account</h1>
          <p>Set up your LeadScout-AI workspace.</p>
        </header>
        <form className="form-stack" onSubmit={submit}>
          {error && <div className="error-state">{error}</div>}
          <label>Full name<input value={fullName} onChange={(e) => setFullName(e.target.value)} placeholder="Maya Lin" required /></label>
          <label>Email<input type="email" value={email} onChange={(e) => setEmail(e.target.value)} placeholder="maya.lin@leadscout.local" required /></label>
          <label>Password<input type="password" value={password} onChange={(e) => setPassword(e.target.value)} placeholder="Minimum 8 characters" minLength={8} required /></label>
          <label>Confirm password<input type="password" value={confirm} onChange={(e) => setConfirm(e.target.value)} required /></label>
          <button className="button primary" type="submit" disabled={loading}>{loading ? 'Creating...' : 'Create account'}</button>
        </form>
        <footer className="auth-footer">Already have an account? <Link to="/login">Sign in</Link></footer>
      </div>
    </main>
  );
}
````

## File: frontend/src/pages/WorkspacePage.tsx
````typescript
import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import api from '../api';
import type { Lead } from './Leads';

type Props = {
  title: string;
  eyebrow: string;
  icon: string;
  filter?: 'HOT' | 'WARM' | 'COLD';
};

export default function WorkspacePage({ title, eyebrow, icon, filter }: Props) {
  const [leads, setLeads] = useState<Lead[]>([]);
  const [searches, setSearches] = useState<Array<{ id: number; criteria: string; status: string; discoveredCount: number }>>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    Promise.all([api.get('/leads'), api.get('/dashboard')])
      .then(([leadResponse, dashboardResponse]) => {
        setLeads(leadResponse.data);
        setSearches(dashboardResponse.data.recentSearches || []);
      })
      .catch((err) => setError(err?.response?.data?.error || `Unable to load ${title}`))
      .finally(() => setLoading(false));
  }, [title]);

  const filtered = filter ? leads.filter((lead) => lead.category === filter) : leads;
  return (
    <>
      <div className="page-heading">
        <div><p className="eyebrow">{eyebrow}</p><h1>{title}</h1></div>
        <Link className="button primary" to="/pipeline"><span className="material-symbols-outlined">rocket_launch</span>Run pipeline</Link>
      </div>
      {error ? <div className="error-state">{error}</div> : loading ? <div className="loading-state">Loading workspace...</div> : (
        <section className="panel">
          <div className="panel-heading">
            <div><p className="eyebrow">Connected data</p><h2>{title === 'Monitoring' ? 'Recent agent and search activity' : 'Workspace records'}</h2></div>
            <span className="material-symbols-outlined">{icon}</span>
          </div>
          {title === 'Monitoring' ? (
            searches.length ? <div className="table-wrap"><table><thead><tr><th>Search</th><th>Status</th><th>Discovered</th></tr></thead><tbody>{searches.map((search) => <tr key={search.id}><td>{search.criteria}</td><td>{search.status}</td><td>{search.discoveredCount}</td></tr>)}</tbody></table></div> :
              <div className="empty-state"><span className="material-symbols-outlined">monitoring</span><h2>No execution history</h2><p>Run a pipeline to begin monitoring.</p></div>
          ) : filtered.length ? (
            <div className="table-wrap"><table><thead><tr><th>Company</th><th>Category</th><th>Score</th><th>Status</th><th /></tr></thead><tbody>{filtered.slice(0, 20).map((lead) => <tr key={lead.id}><td><Link className="company-link" to={`/leads/${lead.id}`}><strong>{lead.companyName}</strong><span>{lead.domain}</span></Link></td><td><span className={`badge ${lead.category.toLowerCase()}`}>{lead.category}</span></td><td>{lead.score}/100</td><td>{lead.status}</td><td><Link className="icon-button" to={`/leads/${lead.id}`}><span className="material-symbols-outlined">chevron_right</span></Link></td></tr>)}</tbody></table></div>
          ) : (
            <div className="empty-state"><span className="material-symbols-outlined">{icon}</span><h2>No records available</h2><p>Run the discovery pipeline to populate this workspace.</p></div>
          )}
        </section>
      )}
    </>
  );
}
````

## File: frontend/src/api.ts
````typescript
import axios from 'axios';

const api = axios.create({
  baseURL: import.meta.env.VITE_API_URL || 'http://localhost:8080/api',
});

api.interceptors.request.use((config) => {
  const token = localStorage.getItem('leadscout_token');
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

api.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error?.response?.status === 401) {
      localStorage.removeItem('leadscout_token');
      localStorage.removeItem('leadscout_user');
      if (window.location.pathname !== '/login') window.location.assign('/login');
    }
    return Promise.reject(error);
  },
);

export default api;
````

## File: frontend/src/App.css
````css
.counter {
  font-size: 16px;
  padding: 5px 10px;
  border-radius: 5px;
  color: var(--accent);
  background: var(--accent-bg);
  border: 2px solid transparent;
  transition: border-color 0.3s;
  margin-bottom: 24px;

  &:hover {
    border-color: var(--accent-border);
  }
  &:focus-visible {
    outline: 2px solid var(--accent);
    outline-offset: 2px;
  }
}

.hero {
  position: relative;

  .base,
  .framework,
  .vite {
    inset-inline: 0;
    margin: 0 auto;
  }

  .base {
    width: 170px;
    position: relative;
    z-index: 0;
  }

  .framework,
  .vite {
    position: absolute;
  }

  .framework {
    z-index: 1;
    top: 34px;
    height: 28px;
    transform: perspective(2000px) rotateZ(300deg) rotateX(44deg) rotateY(39deg)
      scale(1.4);
  }

  .vite {
    z-index: 0;
    top: 107px;
    height: 26px;
    width: auto;
    transform: perspective(2000px) rotateZ(300deg) rotateX(40deg) rotateY(39deg)
      scale(0.8);
  }
}

#center {
  display: flex;
  flex-direction: column;
  gap: 25px;
  place-content: center;
  place-items: center;
  flex-grow: 1;

  @media (max-width: 1024px) {
    padding: 32px 20px 24px;
    gap: 18px;
  }
}

#next-steps {
  display: flex;
  border-top: 1px solid var(--border);
  text-align: left;

  & > div {
    flex: 1 1 0;
    padding: 32px;
    @media (max-width: 1024px) {
      padding: 24px 20px;
    }
  }

  .icon {
    margin-bottom: 16px;
    width: 22px;
    height: 22px;
  }

  @media (max-width: 1024px) {
    flex-direction: column;
    text-align: center;
  }
}

#docs {
  border-right: 1px solid var(--border);

  @media (max-width: 1024px) {
    border-right: none;
    border-bottom: 1px solid var(--border);
  }
}

#next-steps ul {
  list-style: none;
  padding: 0;
  display: flex;
  gap: 8px;
  margin: 32px 0 0;

  .logo {
    height: 18px;
  }

  a {
    color: var(--text-h);
    font-size: 16px;
    border-radius: 6px;
    background: var(--social-bg);
    display: flex;
    padding: 6px 12px;
    align-items: center;
    gap: 8px;
    text-decoration: none;
    transition: box-shadow 0.3s;

    &:hover {
      box-shadow: var(--shadow);
    }
    .button-icon {
      height: 18px;
      width: 18px;
    }
  }

  @media (max-width: 1024px) {
    margin-top: 20px;
    flex-wrap: wrap;
    justify-content: center;

    li {
      flex: 1 1 calc(50% - 8px);
    }

    a {
      width: 100%;
      justify-content: center;
      box-sizing: border-box;
    }
  }
}

#spacer {
  height: 88px;
  border-top: 1px solid var(--border);
  @media (max-width: 1024px) {
    height: 48px;
  }
}

.ticks {
  position: relative;
  width: 100%;

  &::before,
  &::after {
    content: '';
    position: absolute;
    top: -4.5px;
    border: 5px solid transparent;
  }

  &::before {
    left: 0;
    border-left-color: var(--border);
  }
  &::after {
    right: 0;
    border-right-color: var(--border);
  }
}
````

## File: frontend/src/App.tsx
````typescript
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AuthProvider, useAuth } from './auth';
import AppShell from './components/AppShell';
import Login from './pages/Login';
import Register from './pages/Register';
import Dashboard from './pages/Dashboard';
import Leads from './pages/Leads';
import Pipeline from './pages/Pipeline';
import LeadDetail from './pages/LeadDetail';
import Analytics from './pages/Analytics';
import WorkspacePage from './pages/WorkspacePage';
import PlaceholderPage from './pages/PlaceholderPage';

function Protected({ children }: { children: React.ReactNode }) {
  const { token } = useAuth();
  return token ? <AppShell>{children}</AppShell> : <Navigate to="/login" replace />;
}

function Public({ children }: { children: React.ReactNode }) {
  const { token } = useAuth();
  return token ? <Navigate to="/dashboard" replace /> : children;
}

export default function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<Public><Login /></Public>} />
          <Route path="/register" element={<Public><Register /></Public>} />
          <Route path="/dashboard" element={<Protected><Dashboard /></Protected>} />
          <Route path="/pipeline" element={<Protected><Pipeline /></Protected>} />
          <Route path="/leads" element={<Protected><Leads /></Protected>} />
          <Route path="/leads/:id" element={<Protected><LeadDetail /></Protected>} />
          <Route path="/analytics" element={<Protected><Analytics /></Protected>} />
          <Route path="/campaigns" element={<Protected><WorkspacePage title="Campaigns" eyebrow="Outreach" icon="campaign" /></Protected>} />
          <Route path="/signals" element={<Protected><WorkspacePage title="Signals" eyebrow="Intelligence" icon="sensors" filter="HOT" /></Protected>} />
          <Route path="/opportunities" element={<Protected><WorkspacePage title="Opportunities" eyebrow="Intelligence" icon="target" filter="WARM" /></Protected>} />
          <Route path="/research" element={<Protected><WorkspacePage title="Research" eyebrow="Intelligence" icon="travel_explore" /></Protected>} />
          <Route path="/network" element={<Protected><WorkspacePage title="Network" eyebrow="Intelligence" icon="hub" /></Protected>} />
          <Route path="/monitoring" element={<Protected><WorkspacePage title="Monitoring" eyebrow="System" icon="monitoring" /></Protected>} />
          <Route path="/settings" element={<Protected><PlaceholderPage title="Settings" icon="settings" /></Protected>} />
          <Route path="*" element={<Navigate to="/dashboard" replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
}
````

## File: frontend/src/auth.tsx
````typescript
import { createContext, useContext, useState, type ReactNode } from 'react';
import api from './api';

export type User = { id: number; fullName: string; email: string; role: string };
type AuthResponse = { token: string; user: User };
type AuthContextType = {
  token: string | null;
  user: User | null;
  login: (email: string, password: string) => Promise<void>;
  register: (fullName: string, email: string, password: string) => Promise<void>;
  logout: () => void;
};

const AuthContext = createContext<AuthContextType | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [token, setToken] = useState(() => localStorage.getItem('leadscout_token'));
  const [user, setUser] = useState<User | null>(() => {
    const stored = localStorage.getItem('leadscout_user');
    return stored ? JSON.parse(stored) : null;
  });

  const save = (response: AuthResponse) => {
    localStorage.setItem('leadscout_token', response.token);
    localStorage.setItem('leadscout_user', JSON.stringify(response.user));
    setToken(response.token);
    setUser(response.user);
  };

  const login = async (email: string, password: string) => {
    const { data } = await api.post<AuthResponse>('/auth/login', { email, password });
    save(data);
  };
  const register = async (fullName: string, email: string, password: string) => {
    const { data } = await api.post<AuthResponse>('/auth/register', { fullName, email, password });
    save(data);
  };
  const logout = () => {
    void api.post('/auth/logout').catch(() => undefined).finally(() => {
    localStorage.removeItem('leadscout_token');
    localStorage.removeItem('leadscout_user');
    setToken(null);
    setUser(null);
    });
  };
  return <AuthContext.Provider value={{ token, user, login, register, logout }}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) throw new Error('useAuth must be used inside AuthProvider');
  return context;
}
````

## File: frontend/src/index.css
````css
:root {
  font-family: "Spline Sans", sans-serif;
  color: #111111;
  background: #fafafa;
  font-synthesis: none;
  text-rendering: optimizeLegibility;
  --primary: #111111;
  --border: #d4d4d8;
  --muted: #52525b;
  --surface: #ffffff;
  --surface-low: #f4f4f5;
  --success: #15803d;
  --warning: #b45309;
  --info: #0369a1;
  --danger: #ba1a1a;
}
* { box-sizing: border-box; }
body { margin: 0; min-width: 320px; min-height: 100vh; }
button, input, textarea, select { font: inherit; }
a { color: inherit; }
.material-symbols-outlined { font-family: "Material Symbols Outlined"; font-weight: normal; font-style: normal; line-height: 1; letter-spacing: normal; text-transform: none; display: inline-block; white-space: nowrap; word-wrap: normal; direction: ltr; }
.app-shell { min-height: 100vh; }
.topbar { position: sticky; top: 0; z-index: 30; height: 56px; background: #fff; border-bottom: 1px solid var(--border); }
.topbar-inner { max-width: 1440px; height: 100%; margin: 0 auto; padding: 0 24px; display: flex; align-items: center; justify-content: space-between; }
.brand { display: flex; align-items: center; gap: 10px; text-decoration: none; font-family: "Plus Jakarta Sans"; font-weight: 700; }
.brand-mark { width: 32px; height: 32px; border-radius: 6px; background: var(--primary); color: #fff; display: inline-flex; align-items: center; justify-content: center; font-size: 20px; }
.desktop-nav { display: flex; align-items: center; gap: 4px; margin-right: auto; margin-left: 28px; }
.nav-item { height: 34px; padding: 0 10px; border-radius: 6px; display: flex; align-items: center; gap: 6px; color: var(--muted); text-decoration: none; font-size: 13px; font-weight: 600; }
.nav-item .material-symbols-outlined { font-size: 18px; }
.nav-item:hover, .nav-item.active { color: var(--primary); background: #e4e4e7; }
.user-actions, .button-row { display: flex; align-items: center; gap: 8px; }
.avatar { width: 32px; height: 32px; border-radius: 50%; background: var(--primary); color: #fff; display: flex; align-items: center; justify-content: center; text-decoration: none; font-size: 12px; font-weight: 700; }
.icon-button { width: 36px; height: 36px; border: 1px solid var(--border); border-radius: 6px; background: #fff; color: #111; display: inline-flex; align-items: center; justify-content: center; cursor: pointer; text-decoration: none; }
.icon-button:hover { background: var(--surface-low); }
.mobile-menu, .mobile-nav { display: none; }
.page-frame { max-width: 1440px; margin: 0 auto; padding: 32px 24px 64px; }
.page-heading { display: flex; align-items: center; justify-content: space-between; gap: 16px; margin-bottom: 24px; }
.page-heading h1 { margin: 4px 0 0; font-family: "Plus Jakarta Sans"; font-size: 28px; letter-spacing: -0.4px; }
.eyebrow { margin: 0; color: var(--muted); font-size: 11px; line-height: 16px; text-transform: uppercase; letter-spacing: 1.1px; font-weight: 700; }
.button { height: 40px; border-radius: 6px; border: 1px solid var(--border); padding: 0 14px; display: inline-flex; align-items: center; justify-content: center; gap: 7px; text-decoration: none; font-size: 13px; font-weight: 700; cursor: pointer; }
.button.primary { background: var(--primary); color: #fff; border-color: var(--primary); }
.button.primary:hover { background: #27272a; }
.button.secondary { background: #fff; color: #111; }
.button:disabled { opacity: 0.65; cursor: wait; }
.metric-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 16px; margin-bottom: 16px; }
.metric-card { min-height: 112px; border: 1px solid var(--border); border-radius: 8px; background: #fff; padding: 16px; display: flex; align-items: flex-start; gap: 12px; }
.metric-icon { width: 36px; height: 36px; border-radius: 6px; background: var(--surface-low); display: inline-flex; align-items: center; justify-content: center; }
.metric-card div { display: flex; flex-direction: column; }
.metric-card div span { color: var(--muted); font-size: 12px; }
.metric-card strong { margin-top: 8px; font-family: "Plus Jakarta Sans"; font-size: 26px; }
.dashboard-grid { display: grid; grid-template-columns: 1fr 1.4fr; gap: 16px; }
.panel { border: 1px solid var(--border); border-radius: 8px; background: #fff; }
.panel-heading { min-height: 72px; padding: 16px 20px; border-bottom: 1px solid #e4e4e7; display: flex; align-items: center; justify-content: space-between; }
.panel-heading h2 { margin: 3px 0 0; font-family: "Plus Jakarta Sans"; font-size: 18px; }
.distribution { padding: 20px; display: grid; gap: 10px; }
.distribution-row { height: 44px; display: grid; grid-template-columns: 10px 1fr auto; align-items: center; gap: 8px; border-bottom: 1px solid #f4f4f5; font-size: 13px; }
.distribution-row strong { font-family: "Red Hat Mono"; }
.dot { width: 8px; height: 8px; border-radius: 50%; }
.dot.hot { background: #ba1a1a; }.dot.warm { background: #b45309; }.dot.cold { background: #0369a1; }
.chart { height: 260px; padding: 20px; }
.toolbar { min-height: 68px; padding: 12px 16px; border-bottom: 1px solid #e4e4e7; display: flex; justify-content: space-between; gap: 12px; }
.search-box { min-width: 300px; height: 40px; border: 1px solid var(--border); border-radius: 6px; display: flex; align-items: center; gap: 8px; padding: 0 10px; }
.search-box input { border: 0; outline: 0; width: 100%; }
.search-box .material-symbols-outlined { color: var(--muted); font-size: 18px; }
select { height: 40px; border: 1px solid var(--border); border-radius: 6px; background: #fff; padding: 0 10px; }
.table-wrap { overflow-x: auto; }
table { width: 100%; border-collapse: collapse; font-size: 13px; }
th { height: 44px; padding: 0 16px; text-align: left; color: var(--muted); background: #fafafa; border-bottom: 1px solid #e4e4e7; font-size: 11px; text-transform: uppercase; letter-spacing: 0.6px; }
td { height: 68px; padding: 8px 16px; border-bottom: 1px solid #e4e4e7; }
.company-link { display: flex; flex-direction: column; text-decoration: none; }
.company-link span { color: var(--muted); font-size: 12px; margin-top: 3px; }
.score { font-family: "Red Hat Mono"; }
.badge { display: inline-flex; height: 24px; align-items: center; border-radius: 999px; padding: 0 8px; font-size: 11px; font-weight: 700; }
.badge.hot { color: #93000a; background: #ffdad6; }.badge.warm { color: #78350f; background: #fef3c7; }.badge.cold { color: #0c4a6e; background: #e0f2fe; }
.empty-state, .loading-state { min-height: 220px; display: flex; flex-direction: column; align-items: center; justify-content: center; text-align: center; color: var(--muted); padding: 32px; gap: 8px; }
.empty-state h2 { margin: 4px 0 0; color: #111; font-size: 18px; }.empty-state p { max-width: 480px; margin: 0 0 12px; }
.error-state { border: 1px solid #fecaca; background: #fff1f2; color: #93000a; border-radius: 6px; padding: 10px 12px; font-size: 13px; }
.success-state { border: 1px solid #bbf7d0; background: #f0fdf4; color: #14532d; border-radius: 6px; padding: 10px 12px; margin-bottom: 16px; font-size: 13px; }
.auth-page { min-height: 100vh; display: flex; align-items: center; justify-content: center; padding: 24px; background: #fafafa; }
.auth-card { width: 100%; max-width: 430px; border: 1px solid var(--border); border-radius: 8px; background: #fff; padding: 32px; }
.auth-header { display: flex; flex-direction: column; align-items: center; text-align: center; gap: 8px; }
.auth-header .brand-mark { width: 40px; height: 40px; }.auth-header h1 { margin: 4px 0 0; font-family: "Plus Jakarta Sans"; font-size: 24px; }.auth-header p { margin: 0; color: var(--muted); font-size: 13px; }
.form-stack { display: grid; gap: 16px; margin-top: 24px; }.form-stack label, .outreach-panel label { display: grid; gap: 7px; color: #111; font-size: 12px; font-weight: 700; }
input, textarea { width: 100%; border: 1px solid var(--border); border-radius: 6px; background: #fff; padding: 9px 11px; outline: none; color: #111; font-size: 14px; }
textarea { resize: vertical; }input:focus, textarea:focus, select:focus { border-color: #111; box-shadow: 0 0 0 1px #111; }
.auth-footer { margin-top: 24px; padding-top: 16px; border-top: 1px solid #e4e4e7; text-align: center; color: var(--muted); font-size: 13px; }.auth-footer a { color: #111; font-weight: 700; }
.pipeline-layout, .detail-grid { display: grid; grid-template-columns: minmax(0, 1.5fr) minmax(260px, 0.7fr); gap: 16px; }
.pipeline-form { padding: 20px; }.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.process-panel { padding: 20px; }.process-panel h2 { margin: 4px 0 16px; font-size: 18px; }
.process-step { display: grid; grid-template-columns: 32px 1fr; gap: 10px; padding: 12px 0; border-bottom: 1px solid #e4e4e7; }.process-step > span { width: 28px; height: 28px; border-radius: 50%; background: #e4e4e7; display: flex; align-items: center; justify-content: center; font-family: "Red Hat Mono"; font-size: 12px; }.process-step p { margin: 3px 0 0; color: var(--muted); font-size: 12px; }
.breadcrumb { display: flex; gap: 8px; color: var(--muted); font-size: 12px; margin-bottom: 10px; }.breadcrumb a { color: #111; }
.detail-main { padding: 0 20px 20px; }.detail-description { line-height: 1.6; }.detail-facts { display: grid; grid-template-columns: repeat(3, 1fr); border: 1px solid #e4e4e7; border-radius: 6px; margin: 20px 0; }.detail-facts div { padding: 14px; display: grid; gap: 5px; border-right: 1px solid #e4e4e7; }.detail-facts div:last-child { border-right: 0; }.detail-facts span { color: var(--muted); font-size: 11px; }.detail-facts strong { font-size: 13px; }.detail-main h3 { margin: 18px 0 6px; }.detail-main p { color: var(--muted); line-height: 1.55; }.source-link { color: #0369a1; font-size: 12px; word-break: break-all; }
.outreach-panel { padding: 0 20px 20px; display: flex; flex-direction: column; }.outreach-panel .panel-heading { margin: 0 -20px 16px; }.outreach-panel label { margin-bottom: 12px; }.outreach-panel .button-row { margin-top: auto; }
.analytics-bars { padding: 20px; display: grid; gap: 18px; }.analytics-row { display: grid; grid-template-columns: 50px 1fr 30px; align-items: center; gap: 12px; font-size: 12px; }.analytics-row div { height: 12px; background: #f4f4f5; border-radius: 999px; overflow: hidden; }.analytics-row i { display: block; height: 100%; background: #18181b; border-radius: 999px; }
@media (max-width: 900px) {
  .desktop-nav { display: none; }.mobile-menu { display: inline-flex; }.mobile-nav { display: grid; grid-template-columns: repeat(2, 1fr); position: absolute; top: 56px; left: 0; right: 0; background: #fff; border-bottom: 1px solid var(--border); padding: 12px 24px; gap: 8px; }.mobile-nav a { padding: 8px; text-decoration: none; border-radius: 6px; }.mobile-nav a.active { background: #e4e4e7; }
  .metric-grid { grid-template-columns: repeat(2, 1fr); }.dashboard-grid, .pipeline-layout, .detail-grid { grid-template-columns: 1fr; }
}
@media (max-width: 600px) {
  .topbar-inner { padding: 0 16px; }.page-frame { padding: 20px 16px 48px; }.page-heading { align-items: flex-start; }.page-heading h1 { font-size: 24px; }.metric-grid { grid-template-columns: 1fr 1fr; }.metric-card { min-height: 96px; }.toolbar { flex-direction: column; }.search-box { min-width: 0; }.form-grid { grid-template-columns: 1fr; }.detail-facts { grid-template-columns: 1fr; }.detail-facts div { border-right: 0; border-bottom: 1px solid #e4e4e7; }.detail-facts div:last-child { border-bottom: 0; }.auth-card { padding: 24px 20px; }.button-row { flex-wrap: wrap; }
}
````

## File: frontend/src/main.tsx
````typescript
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './index.css'
import App from './App.tsx'

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
)
````

## File: frontend/.oxlintrc.json
````json
{
  "$schema": "./node_modules/oxlint/configuration_schema.json",
  "plugins": ["react", "typescript", "oxc"],
  "rules": {
    "react/rules-of-hooks": "error",
    "react/only-export-components": ["warn", { "allowConstantExport": true }]
  }
}
````

## File: frontend/index.html
````html
<!doctype html>
<html lang="en">
  <head>
    <meta charset="UTF-8" />
    <link rel="icon" type="image/svg+xml" href="/favicon.svg" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0" />
    <title>LeadScout-AI</title>
    <link rel="preconnect" href="https://fonts.googleapis.com">
    <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
    <link href="https://fonts.googleapis.com/css2?family=Plus+Jakarta+Sans:wght@500;600;700&family=Spline+Sans:wght@400;500;600&family=Red+Hat+Mono:wght@500&display=swap" rel="stylesheet">
    <link href="https://fonts.googleapis.com/css2?family=Material+Symbols+Outlined:wght,FILL@100..700,0..1&display=block" rel="stylesheet">
  </head>
  <body>
    <div id="root"></div>
    <script type="module" src="/src/main.tsx"></script>
  </body>
</html>
````

## File: frontend/package.json
````json
{
  "name": "frontend",
  "private": true,
  "version": "0.0.0",
  "type": "module",
  "scripts": {
    "dev": "vite",
    "build": "tsc -b && vite build",
    "lint": "oxlint",
    "preview": "vite preview"
  },
  "dependencies": {
    "axios": "^1.22.0",
    "lucide-react": "^1.88.0",
    "react": "^19.3.1",
    "react-dom": "^19.3.1",
    "react-router-dom": "^7.18.7",
    "recharts": "^3.11.3"
  },
  "devDependencies": {
    "@types/node": "^26.6.6",
    "@types/react": "^19.3.0",
    "@types/react-dom": "^19.3.0",
    "@vitejs/plugin-react": "^6.3.0",
    "oxlint": "^1.94.0",
    "typescript": "~7.0.2",
    "vite": "^8.4.0"
  }
}
````

## File: frontend/README.md
````markdown
# React + TypeScript + Vite

This template provides a minimal setup to get React working in Vite with HMR and some Oxlint rules.

Currently, two official plugins are available:

- [@vitejs/plugin-react](https://github.com/vitejs/vite-plugin-react/blob/main/packages/plugin-react) uses [Oxc](https://oxc.rs)
- [@vitejs/plugin-react-swc](https://github.com/vitejs/vite-plugin-react/blob/main/packages/plugin-react-swc) uses [SWC](https://swc.rs/)

## React Compiler

The React Compiler is not enabled on this template because of its impact on dev & build performances. To add it, see [this documentation](https://react.dev/learn/react-compiler/installation).

## Expanding the Oxlint configuration

If you are developing a production application, we recommend enabling type-aware lint rules by installing `tsrs` and editing `.oxlintrc.json`:

```json
{
  "$schema": "./node_modules/oxlint/configuration_schema.json",
  "plugins": ["react", "typescript", "oxc"],
  "options": {
    "typeAware": true
  },
  "rules": {
    "react/rules-of-hooks": "error",
    "react/only-export-components": ["warn", { "allowConstantExport": true }]
  }
}
```

See the [Oxlint rules documentation](https://oxc.rs/docs/guide/usage/linter/rules) for the full list of rules and categories.
````

## File: frontend/tsconfig.app.json
````json
{
  "compilerOptions": {
    "tsBuildInfoFile": "./node_modules/.tmp/tsconfig.app.tsbuildinfo",
    "target": "es2023",
    "lib": ["ES2023", "DOM"],
    "module": "esnext",
    "types": ["vite/client"],
    "allowArbitraryExtensions": true,
    "skipLibCheck": true,

    /* Bundler mode */
    "moduleResolution": "bundler",
    "allowImportingTsExtensions": true,
    "verbatimModuleSyntax": true,
    "moduleDetection": "force",
    "noEmit": true,
    "jsx": "react-jsx",

    /* Linting */
    "noUnusedLocals": true,
    "noUnusedParameters": true,
    "erasableSyntaxOnly": true,
    "noFallthroughCasesInSwitch": true
  },
  "include": ["src"]
}
````

## File: frontend/tsconfig.json
````json
{
  "files": [],
  "references": [
    { "path": "./tsconfig.app.json" },
    { "path": "./tsconfig.node.json" }
  ]
}
````

## File: frontend/tsconfig.node.json
````json
{
  "compilerOptions": {
    "tsBuildInfoFile": "./node_modules/.tmp/tsconfig.node.tsbuildinfo",
    "target": "es2023",
    "lib": ["ES2023"],
    "types": ["node"],
    "skipLibCheck": true,

    /* Bundler mode */
    "module": "nodenext",
    "allowImportingTsExtensions": true,
    "verbatimModuleSyntax": true,
    "moduleDetection": "force",
    "noEmit": true,

    /* Linting */
    "noUnusedLocals": true,
    "noUnusedParameters": true,
    "erasableSyntaxOnly": true,
    "noFallthroughCasesInSwitch": true
  },
  "include": ["vite.config.ts"]
}
````

## File: frontend/vite.config.ts
````typescript
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
})
````
