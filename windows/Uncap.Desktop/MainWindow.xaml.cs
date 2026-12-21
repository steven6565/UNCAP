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
    private readonly List<TabModel> _tabs = new();
    private readonly Dictionary<string, WebView2> _pool = new();
    private string? _activeTabId;
    private int _nextNumber = 1;
    private bool _dark = true;

    public MainWindow()
    {
        InitializeComponent();
        AddPersistentTab("https://example.com");
    }

    private async void AddPersistentTab(string url)
    {
        var tab = new TabModel { Number = _nextNumber++, Url = url, Title = $"Tab #{_nextNumber - 1}" };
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
            await wv.EnsureCoreWebView2Async(env);
            if (!_pool.ContainsKey(tab.Id)) return;
            wv.CoreWebView2.DocumentTitleChanged += (_, _) =>
            {
                if (!_pool.ContainsKey(tab.Id)) return;
                tab.Title = string.IsNullOrWhiteSpace(wv.CoreWebView2.DocumentTitle)
                    ? tab.Title
                    : wv.CoreWebView2.DocumentTitle[..Math.Min(22, wv.CoreWebView2.DocumentTitle.Length)];
                RenderTabStrip();
            };
            wv.CoreWebView2.NavigationStarting += (_, _) =>
            {
                if (!_pool.ContainsKey(tab.Id)) return;
                tab.State = WorkflowState.Loading;
                RenderTabStrip();
            };
            wv.CoreWebView2.NavigationCompleted += (_, e) =>
            {
                if (!_pool.ContainsKey(tab.Id)) return;
                tab.State = e.IsSuccess ? WorkflowState.Completed : WorkflowState.Failed;
                tab.Url = wv.Source?.ToString() ?? tab.Url;
                if (_activeTabId == tab.Id)
                {
                    UrlBox.Text = tab.Url;
                    StatusText.Text = $"Tab #{tab.Number}: {tab.State} (Persistent session)";
                }
                RenderTabStrip();
            };
            // Initial load runs EXACTLY ONCE per tab creation!
            if (Uri.TryCreate(url, UriKind.Absolute, out var initialUri))
                wv.Source = initialUri;
        }
        catch (Exception ex)
        {
            tab.State = WorkflowState.Failed;
            StatusText.Text = $"WebView2 error: {ex.Message}";
        }
        RenderTabStrip();
    }

    private void SelectTab(string tabId)
    {
        _activeTabId = tabId;
        foreach (var (id, view) in _pool)
            view.Visibility = id == tabId ? Visibility.Visible : Visibility.Collapsed;

        var active = _tabs.FirstOrDefault(t => t.Id == tabId);
        if (active != null)
        {
            UrlBox.Text = active.Url;
            StatusText.Text = $"Switched to Tab #{active.Number} ({active.State}) — zero reload";
        }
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
            else _activeTabId = null;
        }
        RenderTabStrip();
    }

    private void RenderTabStrip()
    {
        TabStripPanel.Children.Clear();
        TabCountText.Text = _tabs.Count.ToString();
        foreach (var tab in _tabs)
        {
            var isActive = tab.Id == _activeTabId;
            var btnPanel = new StackPanel { Orientation = Orientation.Horizontal };
            var selectBtn = new Button
            {
                Content = $"#{tab.Number} {tab.Title}",
                Background = new SolidColorBrush((Color)ColorConverter.ConvertFromString(isActive ? "#152340" : "#0B1220")),
                Foreground = new SolidColorBrush((Color)ColorConverter.ConvertFromString(isActive ? "#00D9FF" : "#94A3B8")),
                BorderBrush = new SolidColorBrush((Color)ColorConverter.ConvertFromString(isActive ? "#3478FF" : "#1E293B")),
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
                Foreground = new SolidColorBrush((Color)ColorConverter.ConvertFromString("#FF425F")),
                BorderThickness = new Thickness(0),
                Padding = new Thickness(4, 2, 6, 2)
            };
            closeBtn.Click += (_, _) => CloseTab(idCopy);

            btnPanel.Children.Add(selectBtn);
            btnPanel.Children.Add(closeBtn);
            TabStripPanel.Children.Add(btnPanel);
        }
    }

    private WebView2? ActiveWebView => _activeTabId != null && _pool.TryGetValue(_activeTabId, out var wv) ? wv : null;

    private void NewTab_Click(object sender, RoutedEventArgs e) => AddPersistentTab("https://example.com");
    private void Back_Click(object sender, RoutedEventArgs e) { if (ActiveWebView?.CanGoBack == true) ActiveWebView.GoBack(); }
    private void Forward_Click(object sender, RoutedEventArgs e) { if (ActiveWebView?.CanGoForward == true) ActiveWebView.GoForward(); }
    private void Refresh_Click(object sender, RoutedEventArgs e) => ActiveWebView?.Reload();

    private void Go_Click(object sender, RoutedEventArgs e) => NavigateActive();
    private void UrlBox_KeyDown(object sender, KeyEventArgs e) { if (e.Key == Key.Enter) NavigateActive(); }

    private void NavigateActive()
    {
        var raw = UrlBox.Text.Trim();
        if (string.IsNullOrEmpty(raw)) return;
        if (!raw.StartsWith("http://", StringComparison.OrdinalIgnoreCase) && !raw.StartsWith("https://", StringComparison.OrdinalIgnoreCase))
            raw = "https://" + raw;
        if (ActiveWebView != null && Uri.TryCreate(raw, UriKind.Absolute, out var uri))
            ActiveWebView.Source = uri;
    }

    private void ToggleTheme_Click(object sender, RoutedEventArgs e)
    {
        _dark = !_dark;
        Background = new SolidColorBrush((Color)ColorConverter.ConvertFromString(_dark ? "#030712" : "#F1F6FF"));
        StatusText.Text = _dark ? "Theme: Midnight Dark" : "Theme: Light";
    }

    private void Diagnostics_Click(object sender, RoutedEventArgs e)
    {
        var gemKeySet = !string.IsNullOrWhiteSpace(Environment.GetEnvironmentVariable("GEMINI_API_KEY"));
        MessageBox.Show(
            $"UNCAP Desktop v1.2.0\n" +
            $"Persistent WebView2 Instances: {_pool.Count}\n" +
            $"Open Tabs: {_tabs.Count}\n" +
            $"Gemini Env Key Configured: {(gemKeySet ? "YES (never hardcoded)" : "NO (Local Mode)")}\n\n" +
            "Note: Android Firebase SDKs are unsupported on Windows. Configure GEMINI_API_KEY as an OS environment variable for Gemini API integration.",
            "UNCAP Diagnostics", MessageBoxButton.OK, MessageBoxImage.Information);
    }

    private async void CheckUpdates_Click(object sender, RoutedEventArgs e)
    {
        try
        {
            using var http = new HttpClient();
            http.DefaultRequestHeaders.UserAgent.ParseAdd("UNCAP-Windows/1.2.0");
            var json = await http.GetStringAsync("https://api.github.com/repos/steven6565/UNCAP/releases");
            using var doc = JsonDocument.Parse(json);
            var tag = doc.RootElement.GetArrayLength() > 0 ? doc.RootElement[0].GetProperty("tag_name").GetString() : "none";
            StatusText.Text = $"Latest GitHub tag: {tag}";
        }
        catch (Exception ex)
        {
            StatusText.Text = $"Update check failed (private repo or offline): {ex.Message}";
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
