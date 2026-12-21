using System.Diagnostics;
using System.Net.Http;
using System.Text.Json;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Media;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.Wpf;
using Uncap.Desktop.Models;

namespace Uncap.Desktop;

public partial class MainWindow : Window
{
    private const string CurrentVersion = "1.2.0";
    private const string ReleasesApiUrl = "https://api.github.com/repos/steven6565/UNCAP/releases";
    private const string WebView2DownloadUrl = "https://developer.microsoft.com/en-us/microsoft-edge/webview2/";

    private readonly List<TabModel> _tabs = new();
    private readonly Dictionary<string, WebView2> _pool = new();
    private readonly List<HistoryEntry> _history = new();
    private string? _activeTabId;
    private string _runtimeVersion = "Detecting…";
    private int _nextNumber = 1;
    private bool _dark = true;
    private bool _runtimeWarningShown;

    public MainWindow()
    {
        InitializeComponent();
        AddPersistentTab("https://example.com");
    }

    private async void AddPersistentTab(string url)
    {
        var initialUri = UrlHelper.Normalize(url) ?? new Uri("https://example.com");
        var tab = new TabModel
        {
            Number = _nextNumber++,
            Url = initialUri.ToString(),
            Title = $"Tab #{_nextNumber - 1}"
        };
        _tabs.Add(tab);

        var wv = new WebView2 { Visibility = Visibility.Collapsed };
        _pool[tab.Id] = wv;
        BrowserPoolHost.Children.Add(wv);

        SelectTab(tab.Id);
        StatusText.Text = $"Initializing persistent tab #{tab.Number}…";

        try
        {
            var envDir = System.IO.Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
                "UNCAP", "Profiles", tab.Id);
            var env = await CoreWebView2Environment.CreateAsync(null, envDir);
            if (!_pool.ContainsKey(tab.Id)) return;

            _runtimeVersion = env.BrowserVersionString;
            await wv.EnsureCoreWebView2Async(env);
            if (!_pool.ContainsKey(tab.Id)) return;

            wv.CoreWebView2.DocumentTitleChanged += (_, _) =>
            {
                if (!_pool.ContainsKey(tab.Id)) return;
                var rawTitle = wv.CoreWebView2.DocumentTitle;
                if (!string.IsNullOrWhiteSpace(rawTitle))
                    tab.Title = rawTitle.Length > 22 ? rawTitle[..22] + "…" : rawTitle;
                RenderTabStrip();
            };

            wv.CoreWebView2.SourceChanged += (_, _) =>
            {
                if (!_pool.ContainsKey(tab.Id)) return;
                tab.Url = wv.Source?.ToString() ?? tab.Url;
                if (_activeTabId == tab.Id)
                {
                    UrlBox.Text = tab.Url;
                    UpdateSessionBar(tab);
                }
            };

            wv.CoreWebView2.NavigationStarting += (_, _) =>
            {
                if (!_pool.ContainsKey(tab.Id)) return;
                if (!tab.Paused) tab.State = WorkflowState.Loading;
                RenderTabStrip();
                if (_activeTabId == tab.Id) UpdateSessionBar(tab);
            };

            wv.CoreWebView2.NavigationCompleted += (_, e) =>
            {
                if (!_pool.ContainsKey(tab.Id)) return;
                tab.NavigationCount++;
                if (!tab.Paused)
                    tab.State = e.IsSuccess ? WorkflowState.Completed : WorkflowState.Failed;
                tab.Url = wv.Source?.ToString() ?? tab.Url;
                RecordHistory(tab);
                if (_activeTabId == tab.Id)
                {
                    UrlBox.Text = tab.Url;
                    StatusText.Text = e.IsSuccess
                        ? $"Tab #{tab.Number}: Loaded (Persistent session, zero reload on switch)"
                        : $"Tab #{tab.Number}: Navigation failed ({e.WebErrorStatus})";
                    UpdateSessionBar(tab);
                }
                RenderTabStrip();
            };

            // Initial load runs EXACTLY ONCE per tab creation.
            wv.Source = initialUri;
        }
        catch (WebView2RuntimeNotFoundException)
        {
            tab.State = WorkflowState.Failed;
            StatusText.Text = "Microsoft Edge WebView2 Runtime is missing.";
            if (!_runtimeWarningShown)
            {
                _runtimeWarningShown = true;
                var choice = MessageBox.Show(
                    "Microsoft Edge WebView2 Runtime is required to render webpages.\n\nOpen the official Microsoft download page now?",
                    "WebView2 Runtime Missing",
                    MessageBoxButton.YesNo,
                    MessageBoxImage.Warning);
                if (choice == MessageBoxResult.Yes)
                {
                    Process.Start(new ProcessStartInfo(WebView2DownloadUrl) { UseShellExecute = true });
                }
            }
        }
        catch (Exception ex)
        {
            tab.State = WorkflowState.Failed;
            StatusText.Text = $"WebView2 error: {ex.Message}";
        }

        RenderTabStrip();
        UpdateSessionBar(ActiveTab);
    }

    private void RecordHistory(TabModel tab)
    {
        _history.Insert(0, new HistoryEntry(DateTime.UtcNow, tab.Number, tab.Url, tab.State.ToString()));
        if (_history.Count > 200) _history.RemoveAt(_history.Count - 1);
    }

    private TabModel? ActiveTab => _activeTabId != null ? _tabs.FirstOrDefault(t => t.Id == _activeTabId) : null;
    private WebView2? ActiveWebView => _activeTabId != null && _pool.TryGetValue(_activeTabId, out var wv) ? wv : null;

    private void SelectTab(string tabId)
    {
        _activeTabId = tabId;
        foreach (var (id, view) in _pool)
            view.Visibility = id == tabId ? Visibility.Visible : Visibility.Collapsed;

        var active = ActiveTab;
        if (active != null)
        {
            UrlBox.Text = active.Url;
            PauseResumeBtn.Content = active.Paused ? "Resume" : "Pause";
            StatusText.Text = $"Switched to Tab #{active.Number} ({active.State}) — zero reload";
        }
        UpdateSessionBar(active);
        RenderTabStrip();
    }

    private void CloseTab(string tabId)
    {
        if (_pool.Remove(tabId, out var wv))
        {
            BrowserPoolHost.Children.Remove(wv);
            wv.Dispose();
        }
        _tabs.RemoveAll(t => t.Id == tabId);
        if (_activeTabId == tabId)
        {
            var next = _tabs.LastOrDefault()?.Id;
            if (next != null) SelectTab(next);
            else
            {
                _activeTabId = null;
                UrlBox.Text = "";
                UpdateSessionBar(null);
            }
        }
        RenderTabStrip();
    }

    private void CloseAll_Click(object sender, RoutedEventArgs e)
    {
        foreach (var wv in _pool.Values)
        {
            BrowserPoolHost.Children.Remove(wv);
            wv.Dispose();
        }
        _pool.Clear();
        _tabs.Clear();
        _activeTabId = null;
        UrlBox.Text = "";
        StatusText.Text = "Closed all tabs.";
        UpdateSessionBar(null);
        RenderTabStrip();
    }

    private void UpdateSessionBar(TabModel? tab)
    {
        SessionEngineText.Text = $"WebView2: {_runtimeVersion} • Pool: {_pool.Count}";
        if (tab == null)
        {
            SessionInfoText.Text = "No active tab — click + Tab (Ctrl+T) to start.";
            return;
        }
        SessionInfoText.Text = $"Tab #{tab.Number} • Profile: {tab.Id} • Navigations: {tab.NavigationCount} • State: {tab.State}";
    }

    private void RenderTabStrip()
    {
        TabStripPanel.Children.Clear();
        TabCountText.Text = _tabs.Count.ToString();
        var activeBg = _dark ? "#152340" : "#CFE0FF";
        var inactiveBg = _dark ? "#0B1220" : "#E6EEFA";
        var activeFg = _dark ? "#00D9FF" : "#0B3A99";
        var inactiveFg = _dark ? "#94A3B8" : "#475569";
        var activeBorder = _dark ? "#3478FF" : "#2563EB";
        var inactiveBorder = _dark ? "#1E293B" : "#CBD5E1";

        foreach (var tab in _tabs)
        {
            var isActive = tab.Id == _activeTabId;
            var dot = tab.State switch
            {
                WorkflowState.Completed => "● ",
                WorkflowState.Loading => "◌ ",
                WorkflowState.Paused => "⏸ ",
                WorkflowState.Failed => "✖ ",
                _ => "○ "
            };
            var btnPanel = new StackPanel { Orientation = Orientation.Horizontal };
            var selectBtn = new Button
            {
                Content = $"{dot}#{tab.Number} {tab.Title}",
                Background = BrushFromHex(isActive ? activeBg : inactiveBg),
                Foreground = BrushFromHex(isActive ? activeFg : inactiveFg),
                BorderBrush = BrushFromHex(isActive ? activeBorder : inactiveBorder),
                BorderThickness = new Thickness(1),
                Padding = new Thickness(10, 4, 8, 4),
                Margin = new Thickness(3, 0, 0, 0)
            };
            var idCopy = tab.Id;
            selectBtn.Click += (_, _) => SelectTab(idCopy);

            var closeBtn = new Button
            {
                Content = "×",
                Background = Brushes.Transparent,
                Foreground = BrushFromHex("#FF425F"),
                BorderThickness = new Thickness(0),
                Padding = new Thickness(4, 2, 6, 2)
            };
            closeBtn.Click += (_, _) => CloseTab(idCopy);

            btnPanel.Children.Add(selectBtn);
            btnPanel.Children.Add(closeBtn);
            TabStripPanel.Children.Add(btnPanel);
        }
    }

    private static SolidColorBrush BrushFromHex(string hex) =>
        new((Color)ColorConverter.ConvertFromString(hex));

    private void NewTab_Click(object sender, RoutedEventArgs e) => AddPersistentTab("https://example.com");
    private void Back_Click(object sender, RoutedEventArgs e) { if (ActiveWebView?.CanGoBack == true) ActiveWebView.GoBack(); }
    private void Forward_Click(object sender, RoutedEventArgs e) { if (ActiveWebView?.CanGoForward == true) ActiveWebView.GoForward(); }
    private void Refresh_Click(object sender, RoutedEventArgs e) => ActiveWebView?.Reload();
    private void Stop_Click(object sender, RoutedEventArgs e) { ActiveWebView?.CoreWebView2?.Stop(); }

    private void PauseResume_Click(object sender, RoutedEventArgs e)
    {
        var tab = ActiveTab;
        if (tab == null) return;
        tab.Paused = !tab.Paused;
        tab.State = tab.Paused ? WorkflowState.Paused : WorkflowState.Ready;
        PauseResumeBtn.Content = tab.Paused ? "Resume" : "Pause";
        StatusText.Text = tab.Paused ? $"Tab #{tab.Number} paused." : $"Tab #{tab.Number} resumed.";
        UpdateSessionBar(tab);
        RenderTabStrip();
    }

    private void Go_Click(object sender, RoutedEventArgs e) => NavigateActive();
    private void UrlBox_KeyDown(object sender, KeyEventArgs e) { if (e.Key == Key.Enter) NavigateActive(); }

    private void NavigateActive()
    {
        var uri = UrlHelper.Normalize(UrlBox.Text);
        if (uri == null)
        {
            StatusText.Text = "Enter a valid http:// or https:// URL.";
            return;
        }
        if (ActiveWebView == null)
        {
            AddPersistentTab(uri.ToString());
            return;
        }
        ActiveWebView.Source = uri;
    }

    private void ToggleTheme_Click(object sender, RoutedEventArgs e)
    {
        _dark = !_dark;
        Background = BrushFromHex(_dark ? "#030712" : "#F1F6FF");
        TopTabBar.Background = BrushFromHex(_dark ? "#080F1E" : "#DCE7FA");
        AddressBar.Background = BrushFromHex(_dark ? "#101B33" : "#E8F0FE");
        SessionBar.Background = BrushFromHex(_dark ? "#0A1428" : "#F8FAFF");
        BottomStatusBar.Background = BrushFromHex(_dark ? "#080F1E" : "#DCE7FA");
        BrowserPoolHost.Background = BrushFromHex(_dark ? "#030712" : "#FFFFFF");
        UrlBox.Background = BrushFromHex(_dark ? "#030712" : "#FFFFFF");
        UrlBox.Foreground = BrushFromHex(_dark ? "#F6F8FF" : "#0F172A");
        SessionInfoText.Foreground = BrushFromHex(_dark ? "#00D9FF" : "#0B3A99");
        SessionEngineText.Foreground = BrushFromHex(_dark ? "#94A3B8" : "#475569");
        EngineText.Foreground = BrushFromHex(_dark ? "#94A3B8" : "#475569");
        ThemeBtn.Content = _dark ? "Light" : "Dark";
        StatusText.Text = _dark ? "Theme: Midnight Dark" : "Theme: Clean Light";
        RenderTabStrip();
    }

    private void History_Click(object sender, RoutedEventArgs e)
    {
        var summary = _history.Count == 0
            ? "No navigations recorded yet."
            : string.Join("\n", _history.Take(20).Select(h => $"{h.TimestampUtc:HH:mm:ss} UTC  Tab #{h.TabNumber}  [{h.State}]  {h.Url}"));
        MessageBox.Show(summary, $"UNCAP Session History ({_history.Count})", MessageBoxButton.OK, MessageBoxImage.Information);
    }

    private void Diagnostics_Click(object sender, RoutedEventArgs e)
    {
        var gemKeySet = !string.IsNullOrWhiteSpace(Environment.GetEnvironmentVariable("GEMINI_API_KEY"));
        var active = ActiveTab;
        MessageBox.Show(
            $"UNCAP Desktop v{CurrentVersion} (win-x64)\n" +
            $"WebView2 Runtime: {_runtimeVersion}\n" +
            $"Persistent WebView2 Instances: {_pool.Count}\n" +
            $"Open Tabs: {_tabs.Count}\n" +
            $"Active Tab: {(active != null ? $"#{active.Number} (profile {active.Id}, {active.State})" : "none")}\n" +
            $"History Entries: {_history.Count}\n" +
            $"GEMINI_API_KEY Env Set: {(gemKeySet ? "YES (read from OS env, never hardcoded)" : "NO (Local Mode)")}\n\n" +
            "Note: Android Firebase SDKs are not supported natively on Windows WPF. " +
            "Set GEMINI_API_KEY as an OS environment variable for Gemini integration.",
            "UNCAP Diagnostics", MessageBoxButton.OK, MessageBoxImage.Information);
    }

    private async void CheckUpdates_Click(object sender, RoutedEventArgs e)
    {
        try
        {
            StatusText.Text = "Checking GitHub releases…";
            using var http = new HttpClient { Timeout = TimeSpan.FromSeconds(10) };
            http.DefaultRequestHeaders.UserAgent.ParseAdd($"UNCAP-Windows/{CurrentVersion}");
            var json = await http.GetStringAsync(ReleasesApiUrl);
            using var doc = JsonDocument.Parse(json);
            if (doc.RootElement.GetArrayLength() == 0)
            {
                StatusText.Text = "No GitHub releases published yet.";
                return;
            }
            var latest = doc.RootElement[0];
            var tag = latest.GetProperty("tag_name").GetString() ?? "unknown";
            var pageUrl = latest.GetProperty("html_url").GetString() ?? "https://github.com/steven6565/UNCAP/releases";
            StatusText.Text = $"Current: v{CurrentVersion} • Latest release: {tag}";
            var res = MessageBox.Show(
                $"Current version: v{CurrentVersion}\nLatest GitHub release: {tag}\n\nOpen release page in browser to download the Windows installer?",
                "UNCAP Update Check", MessageBoxButton.YesNo, MessageBoxImage.Information);
            if (res == MessageBoxResult.Yes)
                Process.Start(new ProcessStartInfo(pageUrl) { UseShellExecute = true });
        }
        catch (Exception ex)
        {
            StatusText.Text = $"Update check failed: {ex.Message}";
        }
    }

    private void Window_KeyDown(object sender, KeyEventArgs e)
    {
        if (Keyboard.Modifiers == ModifierKeys.Control)
        {
            if (e.Key == Key.T) AddPersistentTab("https://example.com");
            else if (e.Key == Key.W && _activeTabId != null) CloseTab(_activeTabId);
            else if (e.Key == Key.R) ActiveWebView?.Reload();
            else if (e.Key == Key.L) { UrlBox.Focus(); UrlBox.SelectAll(); }
        }
        else if (e.Key == Key.F5)
        {
            ActiveWebView?.Reload();
        }
    }
}
